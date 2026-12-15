package me.rerere.rikkahub.service.workflow

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import java.time.ZonedDateTime
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

/**
 * Schedules one WorkManager job per time-based workflow, delayed to its next occurrence.
 *
 * WorkManager keeps the jobs across reboots, so there is nothing to restore on boot. They run
 * without being expedited to stay cheap; the trade-off is that runs are not exact.
 *
 * Each job is tagged with the trigger it was scheduled for. A pending job whose trigger is unchanged is left
 * alone, even once its time has passed: it is due, and replacing it would drop the run.
 */
class WorkflowScheduler(private val context: Context) {
    companion object {
        private const val TAG = "WorkflowScheduler"
        private const val WORK_TAG = "workflow"
        private const val TIME_WORK_NAME_PREFIX = "workflow-time:"
        private const val GEOFENCE_WORK_NAME_PREFIX = "workflow-place:"
        private const val TRIGGER_TAG_PREFIX = "workflow-trigger:"
        private const val KEY_ASSISTANT_ID = "assistant_id"
        private const val KEY_WORKFLOW_ID = "workflow_id"
        private const val KEY_SCHEDULED_AT = "scheduled_at"

        fun timeWorkName(assistantId: Uuid, workflowId: Uuid) = "$TIME_WORK_NAME_PREFIX$assistantId:$workflowId"
        fun geofenceWorkName(assistantId: Uuid, workflowId: Uuid) = "$GEOFENCE_WORK_NAME_PREFIX$assistantId:$workflowId"

        /** Which workflow a job runs; [scheduledAt] is when it was due, or 0 when it wasn't due at a set time. */
        class Target(val assistantId: Uuid, val workflowId: Uuid, val scheduledAt: Long)

        fun readTarget(inputData: Data): Target? {
            val assistantId = inputData.getString(KEY_ASSISTANT_ID)?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            val workflowId = inputData.getString(KEY_WORKFLOW_ID)?.let { runCatching { Uuid.parse(it) }.getOrNull() }
            if (assistantId == null || workflowId == null) {
                Log.w(TAG, "Workflow job without a target")
                return null
            }
            return Target(assistantId, workflowId, inputData.getLong(KEY_SCHEDULED_AT, 0L))
        }

        /** On every time-based job: the trigger it was scheduled for. */
        fun triggerTag(trigger: WorkflowTrigger) = "$TRIGGER_TAG_PREFIX$trigger"

        /** Waiting for its time or for the job ahead of it in the chain. */
        fun isPending(state: WorkInfo.State) =
            state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.BLOCKED

        /**
         * Whether the jobs of a workflow are all set for [trigger]: one is running, or a pending one was scheduled
         * for it. That pending job either waits for the same slot that would be computed now, or its time has
         * passed and it is about to start; in both cases enqueuing a new job would only cancel it.
         */
        fun isScheduled(infos: List<WorkInfo>, trigger: WorkflowTrigger): Boolean = infos.any {
            it.state == WorkInfo.State.RUNNING || (isPending(it.state) && triggerTag(trigger) in it.tags)
        }
    }

    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /**
     * Brings the jobs of [workflows] in line with their triggers and cancels time-based jobs that no longer belong
     * to an enabled workflow with an unchanged trigger. A running job is left alone: it queues its own successor
     * through [scheduleNextRun].
     */
    suspend fun applyTimeBased(workflows: List<Pair<Assistant, Workflow>>, now: ZonedDateTime) {
        val nowMillis = now.toInstant().toEpochMilli()
        val wantedNames = mutableSetOf<String>()

        workflows.forEach { (assistant, workflow) ->
            val next = WorkflowSchedule.nextRunAt(workflow.trigger, now, workflow.lastRunAt) ?: return@forEach
            val name = timeWorkName(assistant.id, workflow.id)
            wantedNames += name
            // This runs at every process start, which WorkManager starting a due job is a common cause of
            if (isScheduled(infos(workManager.getWorkInfosForUniqueWork(name)), workflow.trigger)) return@forEach
            workManager.enqueueUniqueWork(
                name,
                ExistingWorkPolicy.REPLACE,
                buildRequest(assistant.id, workflow.id, next, next - nowMillis, name, triggerTag(workflow.trigger)),
            )
        }

        // Geofence jobs share the tag but are enqueued by the receiver, so only touch the time-based ones
        val stale = infos(workManager.getWorkInfosByTag(WORK_TAG)).filter { info ->
            isPending(info.state) &&
                info.tags.any { it.startsWith(TIME_WORK_NAME_PREFIX) && it !in wantedNames }
        }
        stale.forEach { workManager.cancelWorkById(it.id) }
    }

    /**
     * Queues the next run of [workflow] after the job that calls this, which [WorkflowWorker] does as its last step.
     * That job is still running, so the new one is appended to it: WorkManager would cancel a replacement, and it
     * counts the new job's delay from the moment the running one ends.
     */
    suspend fun scheduleNextRun(assistantId: Uuid, workflow: Workflow, now: ZonedDateTime) {
        val next = WorkflowSchedule.nextRunAt(workflow.trigger, now, workflow.lastRunAt) ?: return
        val name = timeWorkName(assistantId, workflow.id)
        workManager.enqueueUniqueWork(
            name,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            buildRequest(
                assistantId,
                workflow.id,
                next,
                next - now.toInstant().toEpochMilli(),
                name,
                triggerTag(workflow.trigger)
            ),
        )
    }

    /** WorkManager answers through ListenableFuture; block for it off the main thread. */
    private suspend fun infos(future: ListenableFuture<List<WorkInfo>>): List<WorkInfo> =
        withContext(Dispatchers.IO) { runCatching { future.get() }.getOrDefault(emptyList()) }

    /** Queues a run for a geofence transition; one that is still waiting or running is kept instead of duplicated. */
    fun enqueueGeofenceRun(assistantId: Uuid, workflowId: Uuid) {
        workManager.enqueueUniqueWork(
            geofenceWorkName(assistantId, workflowId),
            ExistingWorkPolicy.KEEP,
            buildRequest(
                assistantId,
                workflowId,
                scheduledAt = 0L,
                delayMillis = 0L,
                geofenceWorkName(assistantId, workflowId)
            ),
        )
    }

    private fun buildRequest(
        assistantId: Uuid,
        workflowId: Uuid,
        scheduledAt: Long,
        delayMillis: Long,
        vararg tags: String,
    ) = OneTimeWorkRequestBuilder<WorkflowWorker>()
        .setInputData(inputData(assistantId, workflowId, scheduledAt))
        .setInitialDelay(delayMillis.coerceAtLeast(0L), java.util.concurrent.TimeUnit.MILLISECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .addTag(WORK_TAG)
        .apply { tags.forEach(::addTag) }
        .build()

    private fun inputData(assistantId: Uuid, workflowId: Uuid, scheduledAt: Long): Data = workDataOf(
        KEY_ASSISTANT_ID to assistantId.toString(),
        KEY_WORKFLOW_ID to workflowId.toString(),
        KEY_SCHEDULED_AT to scheduledAt,
    )
}
