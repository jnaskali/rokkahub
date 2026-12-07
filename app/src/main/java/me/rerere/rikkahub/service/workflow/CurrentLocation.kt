package me.rerere.rikkahub.service.workflow

import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

// Rokka (downstream feature): Workflows

/**
 * A fresh fix for "use current location". Prefers the fused provider where it exists, then GPS, and falls back to
 * the last known position when none arrives in time.
 */
suspend fun Context.fetchCurrentLocation(timeoutMs: Long = 20_000L): Location? {
    val granted = listOf(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    ).any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
    if (!granted) return null

    val manager = getSystemService(LocationManager::class.java)
    val fused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null
    val provider = listOfNotNull(fused, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        ?: return lastKnownLocation(manager)

    val fresh = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            manager.getCurrentLocation(
                provider,
                signal,
                ContextCompat.getMainExecutor(this@fetchCurrentLocation)
            ) { location ->
                if (continuation.isActive) continuation.resume(location)
            }
            continuation.invokeOnCancellation { signal.cancel() }
        }
    }
    return fresh ?: lastKnownLocation(manager)
}

private fun lastKnownLocation(manager: LocationManager): Location? = runCatching {
    manager.getProviders(true)
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
}.getOrNull()
