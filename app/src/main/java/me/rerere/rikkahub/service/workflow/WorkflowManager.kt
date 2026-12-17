package me.rerere.rikkahub.service.workflow

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.Place
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.utils.SoundEffectPlayer
import java.time.ZonedDateTime
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

private const val TAG = "WorkflowManager"

/** What the app needs from the settings to keep every workflow scheduled. */
data class WorkflowSnapshot(
    val enabledWorkflows: List<Pair<Assistant, Workflow>>,
    val places: List<Place>,
)

fun Settings.workflowSnapshot(): WorkflowSnapshot {
    val enabled = assistants.flatMap { assistant ->
        assistant.workflows.filter { it.enabled }.map { assistant to it }
    }
    val referencedPlaces = enabled.mapNotNull { (_, workflow) ->
        (workflow.trigger as? WorkflowTrigger.Geofence)?.placeId
    }.toSet()
    return WorkflowSnapshot(
        enabledWorkflows = enabled,
        places = this.places.filter { it.id in referencedPlaces },
    )
}

/** The workflow writes a chat tool makes; implemented by [WorkflowManager] so tools don't touch the settings themselves. */
interface WorkflowAccess {
    suspend fun createWorkflow(assistantId: Uuid, workflow: Workflow): Workflow
    suspend fun replaceWorkflow(assistantId: Uuid, workflow: Workflow): Workflow
    suspend fun deleteWorkflow(assistantId: Uuid, workflowId: Uuid)
    fun runNow(assistantId: Uuid, workflowId: Uuid)
}

/**
 * Keeps alarms and proximity alerts in step with the workflows stored on the assistants, and runs them.
 *
 * Every run starts a new conversation for the workflow's assistant, without changing the selected assistant.
 */
class WorkflowManager(
    private val settingsStore: SettingsStore,
    private val chatService: Lazy<ChatService>,
    private val scheduler: WorkflowScheduler,
    private val geofenceRegistrar: GeofenceRegistrar,
    private val appScope: AppScope,
    private val soundEffectPlayer: Lazy<SoundEffectPlayer>,
) : WorkflowAccess {
    private val applyMutex = Mutex()

    /** Applies the current schedules once and again whenever workflows or places change. */
    fun start() {
        appScope.launch(Dispatchers.Default) {
            settingsStore.settingsFlow
                .filter { it.init }
                .map { it.workflowSnapshot() }
                .distinctUntilChanged()
                .collect { apply(it) }
        }
    }

    /** Re-registers alarms and proximity alerts, for example after a reboot, a time zone change or a location grant. */
    suspend fun refresh() {
        apply(settingsStore.awaitLoaded().workflowSnapshot())
    }

    private suspend fun apply(snapshot: WorkflowSnapshot) = applyMutex.withLock {
        val now = ZonedDateTime.now()
        geofenceRegistrar.apply(snapshot.places)
        scheduler.applyTimeBased(
            workflows = snapshot.enabledWorkflows.filter { (_, workflow) ->
                WorkflowSchedule.isTimeBased(
                    workflow.trigger
                )
            },
            now = now,
        )
    }

    /** Called by [WorkflowWorker], with what the alarm or proximity alert queued. [scheduledAt] is 0 without a set time. */
    suspend fun runFromWorker(assistantId: Uuid, workflowId: Uuid, scheduledAt: Long) {
        val workflow = findWorkflow(assistantId, workflowId) ?: return
        if (!workflow.enabled) return
        val trigger = workflow.trigger
        val now = System.currentTimeMillis()

        when (trigger) {
            is WorkflowTrigger.Geofence -> {
                val lastRun = workflow.lastRunAt ?: 0L
                // Proximity alerts report duplicates and flap at the edge of the fence
                if (now - lastRun < WorkflowSchedule.GEOFENCE_COOLDOWN_MS) return
            }

            else -> if (workflow.skipIfLate && scheduledAt > 0L &&
                now - scheduledAt > WorkflowSchedule.LATE_THRESHOLD_MS) {
                // A one-shot that was skipped is over; the other triggers just wait for their next slot
                if (trigger is WorkflowTrigger.Once) {
                    updateWorkflow(assistantId, workflowId) { it.copy(lastRunAt = now, enabled = false) }
                }
                return
            }
        }

        run(assistantId, workflow, startedAt = now, notify = true)
    }

    /**
     * Registers the alarm for the slot after the one that fired. Serialised with [apply], which may be cancelling
     * the very alarm at that moment; the next apply removes it again if the workflow is gone in the meantime.
     */
    suspend fun scheduleAfterAlarm(fired: WorkflowFiredAlarm) = applyMutex.withLock {
        scheduler.scheduleAfterAlarm(fired)
    }

    /** "Run now" from the editor: the same run as a trigger would start, whether or not the workflow is enabled. */
    override fun runNow(assistantId: Uuid, workflowId: Uuid) {
        appScope.launch {
            findWorkflow(assistantId, workflowId)?.let { workflow ->
                run(assistantId, workflow, startedAt = System.currentTimeMillis(), notify = false)
            }
        }
    }

    /** Queues a run for every enabled workflow bound to [placeId] with the given [transition]. */
    suspend fun enqueueGeofenceRuns(placeId: Uuid, transition: GeofenceTransition) {
        settingsStore.awaitLoaded().assistants.forEach { assistant ->
            assistant.workflows.forEach { workflow ->
                val trigger = workflow.trigger as? WorkflowTrigger.Geofence ?: return@forEach
                if (workflow.enabled && trigger.placeId == placeId && trigger.transition == transition) {
                    scheduler.enqueueGeofenceRun(assistant.id, workflow.id)
                }
            }
        }
    }

    private suspend fun findWorkflow(assistantId: Uuid, workflowId: Uuid): Workflow? =
        settingsStore.awaitLoaded().assistants.find { it.id == assistantId }?.workflows?.find { it.id == workflowId }

    private suspend fun run(assistantId: Uuid, workflow: Workflow, startedAt: Long, notify: Boolean) {
        val trigger = workflow.trigger
        try {
            chatService.value.runWorkflow(assistantId, workflow.prompt, workflow.chatModelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Workflow ${workflow.id} didn't finish", e)
        }
        // Triggered runs happen while nobody is watching; "Run now" is started from the editor and stays silent
        if (notify) soundEffectPlayer.value.play(R.raw.bingbingbing)
        // Recorded after the run so a re-applied schedule can't cancel the job that is still running
        updateWorkflow(assistantId, workflow.id) {
            it.copy(lastRunAt = startedAt, enabled = if (trigger is WorkflowTrigger.Once) false else it.enabled)
        }
    }

    private suspend fun updateWorkflow(assistantId: Uuid, workflowId: Uuid, transform: (Workflow) -> Workflow) =
        updateAssistantWorkflows(assistantId) { workflows ->
            workflows.map { workflow -> if (workflow.id == workflowId) transform(workflow) else workflow }
        }

    /** Adds [workflow] to the assistant. The schedules are re-applied by [start] once the settings change. */
    override suspend fun createWorkflow(assistantId: Uuid, workflow: Workflow): Workflow {
        updateAssistantWorkflows(assistantId) { it + workflow }
        return workflow
    }

    /** Saves an edited [workflow] in place of the one with the same id. */
    override suspend fun replaceWorkflow(assistantId: Uuid, workflow: Workflow): Workflow {
        updateAssistantWorkflows(assistantId) { workflows ->
            workflows.map { if (it.id == workflow.id) workflow else it }
        }
        return workflow
    }

    override suspend fun deleteWorkflow(assistantId: Uuid, workflowId: Uuid) {
        updateAssistantWorkflows(assistantId) { workflows -> workflows.filterNot { it.id == workflowId } }
    }

    private suspend fun updateAssistantWorkflows(
        assistantId: Uuid,
        transform: (List<Workflow>) -> List<Workflow>,
    ) {
        settingsStore.update { settings ->
            settings.copy(
                assistants = settings.assistants.map { assistant ->
                    if (assistant.id != assistantId) return@map assistant
                    assistant.copy(workflows = transform(assistant.workflows))
                }
            )
        }
    }
}
