package me.rerere.rikkahub.service.workflow

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import me.rerere.rikkahub.data.model.Place

// Rokka (downstream feature): Workflows

/**
 * Keeps one proximity alert per place that an enabled geofence workflow refers to.
 *
 * Proximity alerts are event-driven: the system wakes the app on enter and exit, so nothing is polled. Large radii
 * lean on the network (cell and Wi-Fi) provider, small ones make it use GPS more often. Alerts don't survive a reboot,
 * so [apply] runs again whenever the process starts.
 */
class GeofenceRegistrar(private val context: Context) {
    companion object {
        private const val TAG = "GeofenceRegistrar"
        const val ACTION_PROXIMITY = "me.rerere.rikkahub.action.WORKFLOW_PROXIMITY"
        const val EXTRA_PLACE_ID = "place_id"
    }

    private val registered = mutableSetOf<String>()

    fun hasLocationPermission(): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Registers alerts for [places] and removes the ones that are no longer referenced. */
    fun apply(places: List<Place>) {
        val manager = context.getSystemService(LocationManager::class.java)
        val wanted = places.associateBy { it.id.toString() }

        if (!hasLocationPermission()) {
            registered.forEach { remove(manager, it) }
            registered.clear()
            return
        }

        registered.filter { it !in wanted }.forEach { remove(manager, it) }
        wanted.values.forEach { place ->
            if (place.id.toString() in registered) return@forEach
            runCatching {
                manager.addProximityAlert(
                    place.latitude,
                    place.longitude,
                    place.radiusMeters.toFloat(),
                    -1L,
                    pendingIntent(place.id.toString())
                )
            }.onSuccess {
                registered += place.id.toString()
            }.onFailure { Log.w(TAG, "Failed to register proximity alert for ${place.name}", it) }
        }
    }

    private fun remove(manager: LocationManager, placeId: String) {
        runCatching { manager.removeProximityAlert(pendingIntent(placeId)) }
        registered -= placeId
    }

    // Mutable: the system adds LocationManager.EXTRA_PROXIMITY_ENTERING to the intent
    private fun pendingIntent(placeId: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        placeId.hashCode(),
        Intent(context, GeofenceReceiver::class.java).apply {
            action = ACTION_PROXIMITY
            putExtra(EXTRA_PLACE_ID, placeId)
        },
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

private val PERMISSIONS = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
