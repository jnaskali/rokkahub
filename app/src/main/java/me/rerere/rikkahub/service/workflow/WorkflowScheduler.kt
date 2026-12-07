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
import java.time.ZonedDateTime
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

/**
 * Schedules one WorkManager job per time-based workflow, delayed to its next occurrence.
 *
 * WorkManager keeps the jobs across reboots, so there is nothing to restore on boot. They run
 * without being expedited to stay cheap; the trade-off is that runs are not exact.
 */
class WorkflowScheduler(private val context: Context) {
    companion object {
        private const val TAG = "WorkflowScheduler"
        private const val WORK_TAG = "workflow"
        private const val TIME_WORK_NAME_PREFIX = "workflow-time:"
        private const val GEOFENCE_WORK_NAME_PREFIX = "workflow-place:"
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
    }

    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /**
     * Replaces the pending jobs of [workflows] and cancels time-based jobs that no longer belong to an enabled workflow.
     * A job that is running is left alone: it reschedules itself when it records its last run time.
     */
    suspend fun applyTimeBased(workflows: List<Pair<Assistant, Workflow>>, now: ZonedDateTime) {
        val nowMillis = now.toInstant().toEpochMilli()
        val wantedNames = mutableSetOf<String>()

        workflows.forEach { (assistant, workflow) ->
            val next = WorkflowSchedule.nextRunAt(workflow.trigger, now, workflow.lastRunAt) ?: return@forEach
            val name = timeWorkName(assistant.id, workflow.id)
            wantedNames += name
            val running = infos(workManager.getWorkInfosForUniqueWork(name))
                .any { it.state == WorkInfo.State.RUNNING }
            if (running) return@forEach
            workManager.enqueueUniqueWork(
                name,
                ExistingWorkPolicy.REPLACE,
                buildRequest(assistant.id, workflow.id, scheduledAt = next, delayMillis = next - nowMillis, tag = name),
            )
        }

        // Geofence jobs share the tag but are enqueued by the receiver, so only touch the time-based ones
        val stale = infos(workManager.getWorkInfosByTag(WORK_TAG)).filter { info ->
            info.state == WorkInfo.State.ENQUEUED &&
                info.tags.any { it.startsWith(TIME_WORK_NAME_PREFIX) && it !in wantedNames }
        }
        stale.forEach { workManager.cancelWorkById(it.id) }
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
                tag = geofenceWorkName(assistantId, workflowId)
            ),
        )
    }

    private fun buildRequest(
        assistantId: Uuid,
        workflowId: Uuid,
        scheduledAt: Long,
        delayMillis: Long,
        tag: String,
    ) = OneTimeWorkRequestBuilder<WorkflowWorker>()
        .setInputData(inputData(assistantId, workflowId, scheduledAt))
        .setInitialDelay(delayMillis.coerceAtLeast(0L), java.util.concurrent.TimeUnit.MILLISECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .addTag(WORK_TAG)
        .addTag(tag)
        .build()

    private fun inputData(assistantId: Uuid, workflowId: Uuid, scheduledAt: Long): Data = workDataOf(
        KEY_ASSISTANT_ID to assistantId.toString(),
        KEY_WORKFLOW_ID to workflowId.toString(),
        KEY_SCHEDULED_AT to scheduledAt,
    )
}
