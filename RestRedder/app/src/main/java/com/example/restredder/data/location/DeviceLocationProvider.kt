package com.example.restredder.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Reads the device's current location. Shared by the bag list and the map. */
class DeviceLocationProvider(private val context: Context) {

    /** Null when there is no permission, location is off, or no fix comes in time. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Location? {
        val fine = isGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!fine && !coarse) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        // With only approximate location, GPS is not allowed.
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { (fine || it != LocationManager.GPS_PROVIDER) && manager.isProviderEnabled(it) }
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
        return null
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TIMEOUT_MS = 8_000L
    }
}
