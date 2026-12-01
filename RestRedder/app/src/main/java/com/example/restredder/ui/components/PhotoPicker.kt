package com.example.restredder.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.restredder.R

/** What the photo picker needs from a ViewModel. */
interface PhotoPickerCallbacks {
    fun onPhotoPicked(uri: Uri)
    fun createCameraUri(): Uri
    fun onCameraUnavailable()
    fun onPhotoPermissionBlocked(isCamera: Boolean)
    fun onPhotoPermissionDenied(isCamera: Boolean)
}

/** Shows the gallery/camera sheet and handles permissions. Returns "open the sheet". */
@Composable
fun rememberPhotoPicker(callbacks: PhotoPickerCallbacks): () -> Unit {
    val context = LocalContext.current
    var showPhotoSheet by rememberSaveable { mutableStateOf(false) }

    // Source the Android permission dialog is currently open for.
    var requestedSource by rememberSaveable { mutableStateOf<PhotoSource?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(callbacks::onPhotoPicked) }

    // The camera app writes the photo into a temporary file we provide.
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success -> if (success) cameraUri?.let(callbacks::onPhotoPicked) }

    val openSource: (PhotoSource) -> Unit = { source ->
        when (source) {
            PhotoSource.GALLERY -> galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            PhotoSource.CAMERA -> {
                val uri = callbacks.createCameraUri()
                cameraUri = uri
                try {
                    cameraLauncher.launch(uri)
                } catch (e: ActivityNotFoundException) {
                    callbacks.onCameraUnavailable()
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val source = requestedSource ?: return@rememberLauncherForActivityResult
        requestedSource = null
        val isCamera = source == PhotoSource.CAMERA
        when {
            // For the gallery, "only selected photos" (Android 14+) is enough.
            results.values.any { it } -> {
                setPermissionBlocked(context, source, blocked = false)
                openSource(source)
            }
            // Android won't show its dialog anymore: next time we go to the settings.
            !canAskAgain(context, source) -> {
                setPermissionBlocked(context, source, blocked = true)
                callbacks.onPhotoPermissionBlocked(isCamera)
            }
            else -> callbacks.onPhotoPermissionDenied(isCamera)
        }
    }

    // Tapping camera or gallery asks Android's permission dialog right away.
    val onSourceChosen: (PhotoSource) -> Unit = { source ->
        showPhotoSheet = false
        when {
            hasPhotoPermission(context, source) -> {
                setPermissionBlocked(context, source, blocked = false)
                openSource(source)
            }
            isPermissionBlocked(context, source) -> openAppSettings(context)
            else -> {
                requestedSource = source
                permissionLauncher.launch(source.permissions())
            }
        }
    }

    if (showPhotoSheet) {
        PhotoSourceSheet(
            onDismiss = { showPhotoSheet = false },
            onGallery = { onSourceChosen(PhotoSource.GALLERY) },
            onCamera = { onSourceChosen(PhotoSource.CAMERA) }
        )
    }

    return { showPhotoSheet = true }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoSourceSheet(
    onDismiss: () -> Unit,
    onGallery: () -> Unit,
    onCamera: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.choose_from_gallery)) },
                leadingContent = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onGallery)
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.take_photo)) },
                leadingContent = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onCamera)
            )
        }
    }
}
