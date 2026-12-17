package me.rerere.rikkahub.service.workflow

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import java.time.ZonedDateTime
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

/** Which workflow a job or alarm runs for; [scheduledAt] is when it was due, or 0 without a set time. */
class WorkflowTarget(val assistantId: Uuid, val workflowId: Uuid, val scheduledAt: Long)

/** Which workflow a fired alarm belongs to, with the trigger and kind of alarm it was registered for. */
class WorkflowFiredAlarm(val target: WorkflowTarget, val trigger: WorkflowTrigger, val precise: Boolean)

/** An alarm as it was last registered, or the slot of a one-shot that already fired. */
data class WorkflowRegisteredAlarm(val triggerTag: String, val precise: Boolean, val at: Long)

/**
 * Schedules one AlarmManager alarm per time-based workflow and hands each fired slot to WorkManager, which runs it.
 *
 * The alarm is inexact ([AlarmManager.setAndAllowWhileIdle]) by default, which needs no permission and still fires in
 * Doze; a workflow with "Use precise time" gets an exact one while the app is allowed to. When an alarm fires,
 * [WorkflowAlarmReceiver] registers the next one before the run starts, so a crash or a failed run can't break the chain.
 *
 * Alarms can't be read back, so the scheduler remembers each one it registered in its own preferences. A remembered
 * alarm with an unchanged trigger is left alone, even once its time has passed: it is about to fire, or firing.
 */
class WorkflowScheduler(private val context: Context) {
    companion object {
        private const val TAG = "WorkflowScheduler"
        private const val WORK_TAG = "workflow"
        private const val ALARM_NAME_PREFIX = "workflow-time:"

        /** Work name prefix of the delayed jobs that older versions scheduled. */
        private const val LEGACY_TAG = "workflow-time"
        private const val RUN_WORK_NAME_PREFIX = "workflow-run:"
        private const val PLACE_WORK_NAME_PREFIX = "workflow-place:"
        private const val TRIGGER_TAG_PREFIX = "workflow-trigger:"
        private const val PREFERENCES = "rokka_workflow_alarms"
        private const val FIELD_SEPARATOR = "\n"
        private const val KEY_ASSISTANT_ID = "assistant_id"
        private const val KEY_WORKFLOW_ID = "workflow_id"
        private const val KEY_SCHEDULED_AT = "scheduled_at"
        const val ACTION_ALARM = "me.rerere.rikkahub.action.WORKFLOW_ALARM"
        const val EXTRA_ASSISTANT_ID = KEY_ASSISTANT_ID
        const val EXTRA_WORKFLOW_ID = KEY_WORKFLOW_ID
        const val EXTRA_SCHEDULED_AT = KEY_SCHEDULED_AT
        const val EXTRA_TRIGGER = "trigger"
        const val EXTRA_PRECISE = "precise"
        private val json = Json { ignoreUnknownKeys = true }

        /** How long after its time a remembered alarm is still expected to fire, or not to be fired twice. */
        private val GRACE_MS = WorkflowSchedule.LATE_THRESHOLD_MS

        fun runWorkName(assistantId: Uuid, workflowId: Uuid) = "$RUN_WORK_NAME_PREFIX$assistantId:$workflowId"
        fun placeWorkName(assistantId: Uuid, workflowId: Uuid) = "$PLACE_WORK_NAME_PREFIX$assistantId:$workflowId"
        private fun alarmName(assistantId: Uuid, workflowId: Uuid) = "$ALARM_NAME_PREFIX$assistantId:$workflowId"

        fun readTarget(inputData: Data): WorkflowTarget? = target(
            inputData.getString(KEY_ASSISTANT_ID),
            inputData.getString(KEY_WORKFLOW_ID),
            inputData.getLong(KEY_SCHEDULED_AT, 0L),
        )

        fun readFired(intent: Intent): WorkflowFiredAlarm? {
            val target = target(
                intent.getStringExtra(EXTRA_ASSISTANT_ID),
                intent.getStringExtra(EXTRA_WORKFLOW_ID),
                intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L),
            ) ?: return null
            val trigger = intent.getStringExtra(EXTRA_TRIGGER)
                ?.let { runCatching { json.decodeFromString<WorkflowTrigger>(it) }.getOrNull() }
            if (trigger == null) {
                Log.w(TAG, "Workflow alarm without a trigger")
                return null
            }
            return WorkflowFiredAlarm(target, trigger, intent.getBooleanExtra(EXTRA_PRECISE, false))
        }

        private fun target(assistantId: String?, workflowId: String?, scheduledAt: Long): WorkflowTarget? {
            val assistant = assistantId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            val workflow = workflowId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            if (assistant == null || workflow == null) {
                Log.w(TAG, "Workflow alarm or job without a target")
                return null
            }
            return WorkflowTarget(assistant, workflow, scheduledAt)
        }

        /** On every time-based alarm: the trigger it was registered for. */
        fun triggerTag(trigger: WorkflowTrigger) = "$TRIGGER_TAG_PREFIX$trigger"

        /**
         * Whether the alarm remembered for a workflow is still good for [trigger]: it was registered for the same
         * trigger and kind, and its time is ahead or less than [GRACE_MS] ago. An older one never fired (the app was
         * force-stopped) or has already been dealt with, so it is replaced.
         */
        fun isKept(
            registered: WorkflowRegisteredAlarm?,
            trigger: WorkflowTrigger,
            precise: Boolean,
            nowMillis: Long,
        ): Boolean = registered != null &&
            registered.triggerTag == triggerTag(trigger) &&
            registered.precise == precise &&
            nowMillis < registered.at + GRACE_MS

        /** Whether a workflow that asks for a precise time can have it on this device. */
        fun canUseExactAlarms(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private val workManager: WorkManager get() = WorkManager.getInstance(context)
    private val alarmManager: AlarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val preferences get() = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /**
     * Brings the alarms of [workflows] in line with their triggers and removes the ones that no longer belong to an
     * enabled workflow. A run that is going on is left alone; the alarm chain doesn't depend on it.
     */
    suspend fun applyTimeBased(workflows: List<Pair<Assistant, Workflow>>, now: ZonedDateTime) {
        val nowMillis = now.toInstant().toEpochMilli()
        val prefs = preferences
        val wantedNames = mutableSetOf<String>()

        cancelLegacyJobs()

        workflows.forEach { (assistant, workflow) ->
            val next = WorkflowSchedule.nextRunAt(workflow.trigger, now, workflow.lastRunAt) ?: return@forEach
            val name = alarmName(assistant.id, workflow.id)
            wantedNames += name
            val precise = usesExactAlarm(workflow.precise)
            if (isKept(registered(prefs, name), workflow.trigger, precise, nowMillis)) return@forEach
            register(name, assistant.id, workflow.id, workflow.trigger, precise, next)
        }

        prefs.all.keys.filter { it !in wantedNames }.forEach { cancel(it) }
    }

    /**
     * Called by [WorkflowAlarmReceiver] when the alarm of a workflow fired, before anything else happens: registers
     * the alarm for the next slot, counting from the slot that just fired. A one-shot has no next slot; its slot is
     * remembered instead so that it isn't fired a second time while its run is going on.
     */
    fun scheduleAfterAlarm(fired: WorkflowFiredAlarm) {
        val target = fired.target
        val name = alarmName(target.assistantId, target.workflowId)
        val now = ZonedDateTime.now()
        val next = WorkflowSchedule.nextRunAt(fired.trigger, now, target.scheduledAt)
        val tag = triggerTag(fired.trigger)
        if (next == null) {
            preferences.edit {
                putString(
                    name,
                    encode(WorkflowRegisteredAlarm(tag, fired.precise, now.toInstant().toEpochMilli()))
                )
            }
        } else {
            register(name, target.assistantId, target.workflowId, fired.trigger, fired.precise, next)
        }
    }

    /** Drops every remembered alarm; for after a reboot, which clears the alarms themselves. */
    fun forgetAlarms() {
        preferences.edit { clear() }
    }

    /** Queues a run that is due now; one that is still waiting or going on is kept instead of duplicated. */
    fun enqueueRun(assistantId: Uuid, workflowId: Uuid, scheduledAt: Long, workName: String) {
        workManager.enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.KEEP,
            runRequest(assistantId, workflowId, scheduledAt).build(),
        )
    }

    /** Queues a run for a geofence transition. */
    fun enqueueGeofenceRun(assistantId: Uuid, workflowId: Uuid) {
        enqueueRun(assistantId, workflowId, scheduledAt = 0L, placeWorkName(assistantId, workflowId))
    }

    /**
     * WorkManager jobs that older versions delayed to the next run themselves. They no longer fire anything, so a
     * pending one would only sit there; expedited runs carry the "workflow" tag but another work name.
     */
    private suspend fun cancelLegacyJobs() {
        val legacy = infos(workManager.getWorkInfosByTag(LEGACY_TAG))
        legacy.filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
            .forEach { workManager.cancelWorkById(it.id) }
    }

    private fun usesExactAlarm(precise: Boolean) = precise && canUseExactAlarms(context)

    private fun register(
        name: String,
        assistantId: Uuid,
        workflowId: Uuid,
        trigger: WorkflowTrigger,
        precise: Boolean,
        at: Long,
    ) {
        val intent = Intent(context, WorkflowAlarmReceiver::class.java).apply {
            action = ACTION_ALARM
            putExtra(EXTRA_ASSISTANT_ID, assistantId.toString())
            putExtra(EXTRA_WORKFLOW_ID, workflowId.toString())
            putExtra(EXTRA_SCHEDULED_AT, at)
            putExtra(EXTRA_TRIGGER, json.encodeToString(WorkflowTrigger.serializer(), trigger))
            putExtra(EXTRA_PRECISE, precise)
        }
        // Immutable is enough: the system delivers the intent as it is
        val pending = PendingIntent.getBroadcast(
            context,
            name.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            if (precise) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register alarm for workflow $workflowId", e)
            return
        }
        preferences.edit { putString(name, encode(WorkflowRegisteredAlarm(triggerTag(trigger), precise, at))) }
    }

    private fun cancel(name: String) {
        alarmManager.cancel(
            PendingIntent.getBroadcast(
                context,
                name.hashCode(),
                Intent(context, WorkflowAlarmReceiver::class.java).apply { action = ACTION_ALARM },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        )
        preferences.edit { remove(name) }
    }

    private fun registered(prefs: android.content.SharedPreferences, name: String): WorkflowRegisteredAlarm? =
        prefs.getString(name, null)?.split(FIELD_SEPARATOR)?.let { fields ->
            if (fields.size != 3) return@let null
            WorkflowRegisteredAlarm(
                triggerTag = fields[0],
                precise = fields[1].toBoolean(),
                at = fields[2].toLongOrNull() ?: return@let null,
            )
        }

    private fun encode(alarm: WorkflowRegisteredAlarm): String =
        listOf(alarm.triggerTag, alarm.precise.toString(), alarm.at.toString()).joinToString(FIELD_SEPARATOR)

    /** WorkManager answers through ListenableFuture; block for it off the main thread. */
    private suspend fun infos(future: ListenableFuture<List<WorkInfo>>): List<WorkInfo> =
        withContext(Dispatchers.IO) { runCatching { future.get() }.getOrDefault(emptyList()) }

    /**
     * A run starts right away: it was due, and waiting is the alarm's job. Expedited work runs at once out of the
     * background and may hold a foreground notification while the reply is generated.
     */
    private fun runRequest(assistantId: Uuid, workflowId: Uuid, scheduledAt: Long) =
        OneTimeWorkRequestBuilder<WorkflowWorker>()
            .setInputData(
                workDataOf(
                    KEY_ASSISTANT_ID to assistantId.toString(),
                    KEY_WORKFLOW_ID to workflowId.toString(),
                    KEY_SCHEDULED_AT to scheduledAt,
                )
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(WORK_TAG)
}
