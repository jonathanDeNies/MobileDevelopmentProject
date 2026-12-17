package com.example.restredder.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Reads the device's current location. Shared by the bag list and the map. */
class DeviceLocationProvider(private val context: Context) {

    /**
     * A recent last known location, or else a fresh fix, or else an older last known one.
     * Null when there is no permission, location is off, or none of these exists.
     */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Location? {
        val fine = isGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!fine && !coarse) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        // With only approximate location, GPS is not allowed.
        val providers = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            if (fine) LocationManager.GPS_PROVIDER else null
        ).filter { manager.isProviderEnabled(it) }
        // Some phones give no fresh fix with only approximate location, so don't wait if we can.
        newestLastKnown(manager, providers, RECENT_AGE_NANOS)?.let { return it }
        for (provider in providers) {
            val location = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<Location?> { continuation ->
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(
                        manager, provider, signal, ContextCompat.getMainExecutor(context)
                    ) { result -> continuation.resume(result) }
                }
            }
            if (location != null) return location
        }
        // A slightly old location is better than none for showing nearby bags.
        return newestLastKnown(manager, providers, MAX_LAST_KNOWN_AGE_NANOS)
    }

    @SuppressLint("MissingPermission")
    private fun newestLastKnown(
        manager: LocationManager,
        providers: List<String>,
        maxAgeNanos: Long
    ): Location? = providers.mapNotNull { manager.getLastKnownLocation(it) }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos <= maxAgeNanos }
        .maxByOrNull { it.elapsedRealtimeNanos }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        // Per provider, so at most 15 s with all three.
        const val TIMEOUT_MS = 5_000L
        const val RECENT_AGE_NANOS = 10 * 60 * 1_000_000_000L
        const val MAX_LAST_KNOWN_AGE_NANOS = 24 * 60 * 60 * 1_000_000_000L
    }
}
