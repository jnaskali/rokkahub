package me.rerere.rikkahub.service.workflow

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
 * Re-registers the proximity alerts after a reboot. The scheduled WorkManager jobs survive reboots on their own;
 * starting the process is enough for [WorkflowManager] to apply everything again.
 */
class WorkflowBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                GlobalContext.get().get<WorkflowManager>().refresh()
            } catch (e: Exception) {
                Log.e("WorkflowBootReceiver", "Failed to restore workflows after boot", e)
            } finally {
                pending.finish()
            }
        }
    }
}
