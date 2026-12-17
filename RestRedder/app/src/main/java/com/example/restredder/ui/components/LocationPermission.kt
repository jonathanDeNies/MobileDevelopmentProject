package com.example.restredder.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** What the location button should do now. */
enum class LocationAccess { GRANTED, CAN_ASK, BLOCKED }

/** [request] shows the system dialog when [access] is CAN_ASK and opens the app settings when it is BLOCKED. */
class LocationPermissionState(val access: LocationAccess, val request: () -> Unit)

private const val PREFS_NAME = "location_permission"
private const val KEY_BLOCKED = "blocked"
private const val KEY_ASKED_ONCE = "asked_once"
private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

/**
 * Tracks the location permission (precise or approximate counts) and re-checks it every time
 * the screen resumes, so a change made in the app settings shows up. It never loads the
 * location itself: screens do that when [LocationPermissionState.access] becomes GRANTED.
 */
@Composable
fun rememberLocationPermission(): LocationPermissionState {
    val context = LocalContext.current
    // Android can't tell "never asked" from "blocked" before asking, so we remember it ourselves.
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var access by remember { mutableStateOf(checkAccess(context, prefs)) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        // An empty result means Android cancelled the request (e.g. a double tap), not a denial.
        if (results.isEmpty()) return@rememberLauncherForActivityResult
        if (results.values.any { it }) {
            prefs.edit { clear() }
            access = LocationAccess.GRANTED
        } else {
            // Closing the very first dialog with Back must not look like "blocked".
            val blocked = !shouldShowRationale(context) &&
                (rationaleBefore || prefs.getBoolean(KEY_ASKED_ONCE, false))
            prefs.edit {
                putBoolean(KEY_BLOCKED, blocked)
                putBoolean(KEY_ASKED_ONCE, true)
            }
            access = if (blocked) LocationAccess.BLOCKED else LocationAccess.CAN_ASK
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        access = checkAccess(context, prefs)
    }

    return LocationPermissionState(access) {
        when (access) {
            LocationAccess.CAN_ASK -> {
                rationaleBefore = shouldShowRationale(context)
                launcher.launch(LOCATION_PERMISSIONS)
            }
            LocationAccess.BLOCKED -> openAppSettings(context)
            LocationAccess.GRANTED -> Unit
        }
    }
}

private fun checkAccess(context: Context, prefs: SharedPreferences): LocationAccess = when {
    LOCATION_PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    } -> {
        prefs.edit { clear() }
        LocationAccess.GRANTED
    }
    shouldShowRationale(context) -> {
        prefs.edit { remove(KEY_BLOCKED) }
        LocationAccess.CAN_ASK
    }
    prefs.getBoolean(KEY_BLOCKED, false) -> LocationAccess.BLOCKED
    else -> LocationAccess.CAN_ASK
}

private fun shouldShowRationale(context: Context): Boolean {
    val activity = context.findActivity() ?: return false
    return LOCATION_PERMISSIONS.any {
        ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
    }
}

/** Opens this app's page in the system settings, where permissions can be turned on. */
fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
