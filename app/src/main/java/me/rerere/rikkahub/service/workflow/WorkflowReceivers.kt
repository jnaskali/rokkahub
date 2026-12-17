package me.rerere.rikkahub.service.workflow

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.model.GeofenceTransition
import org.koin.core.context.GlobalContext
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

// The SDK no longer exposes LocationManager.EXTRA_PROXIMITY_ENTERING
private const val EXTRA_PROXIMITY_ENTERING = "android.location.extra.PROXIMITY_ENTERING"

/** Receives enter and exit transitions from the proximity alerts registered by [GeofenceRegistrar]. */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GeofenceRegistrar.ACTION_PROXIMITY) return
        val placeId = intent.getStringExtra(GeofenceRegistrar.EXTRA_PLACE_ID)
            ?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: return
        val transition = if (intent.getBooleanExtra(EXTRA_PROXIMITY_ENTERING, false)) {
            GeofenceTransition.ENTER
        } else {
            GeofenceTransition.EXIT
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                GlobalContext.get().get<WorkflowManager>().enqueueGeofenceRuns(placeId, transition)
            } catch (e: Exception) {
                Log.e("GeofenceReceiver", "Failed to queue geofence runs", e)
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Fires when the alarm of a time-based workflow goes off. It registers the alarm for the next slot first, so that
 * neither a crash nor a failed run can break the chain, and then queues the run in WorkManager.
 */
class WorkflowAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WorkflowScheduler.ACTION_ALARM) return
        val fired = WorkflowScheduler.readFired(intent) ?: return
        val scheduler = GlobalContext.get().get<WorkflowScheduler>()
        val manager = GlobalContext.get().get<WorkflowManager>()
        val workName = WorkflowScheduler.runWorkName(fired.target.assistantId, fired.target.workflowId)
        val pending = goAsync()
        // Not on the main thread: it waits for a schedule that is being applied right now
        CoroutineScope(Dispatchers.Default).launch {
            try {
                manager.scheduleAfterAlarm(fired)
                scheduler.enqueueRun(
                    fired.target.assistantId,
                    fired.target.workflowId,
                    fired.target.scheduledAt,
                    workName
                )
            } catch (e: Exception) {
                Log.e("WorkflowAlarmReceiver", "Failed to hand a workflow run to WorkManager", e)
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Registers the alarms and proximity alerts again when the device changed under them: after a reboot, which clears
 * alarms and alerts, when the clock or time zone moves, and when the app is allowed or refused exact alarms.
 */
class WorkflowBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val clearAlarms = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> true
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> false

            else -> return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val koin = GlobalContext.get()
                // The alarms didn't survive the reboot, so the remembered ones would be kept although nothing will fire
                if (clearAlarms) koin.get<WorkflowScheduler>().forgetAlarms()
                koin.get<WorkflowManager>().refresh()
            } catch (e: Exception) {
                Log.e("WorkflowBootReceiver", "Failed to restore workflows after $intent.action", e)
            } finally {
                pending.finish()
            }
        }
    }
}
