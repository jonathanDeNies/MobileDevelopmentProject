package com.example.restredder.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.restredder.AppInfo
import com.example.restredder.R
import com.example.restredder.data.model.PlaceResult
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

// Center of Belgium, used when the location is not known yet.
private const val DEFAULT_LATITUDE = 50.85
private const val DEFAULT_LONGITUDE = 4.35
private const val DEFAULT_ZOOM = 8.0
private const val MY_LOCATION_ZOOM = 14.0
private const val ANIMATION_MS = 600L

/**
 * OpenStreetMap with the customer's own location and one marker per store.
 * Tapping a marker calls [onStoreClick]; tapping the map elsewhere calls [onMapClick].
 * The map only reports events: what is selected lives in the ViewModel.
 */
@Composable
fun StoresMap(
    stores: List<StoreMarker>,
    myLocation: PlaceResult?,
    initialCamera: MapCamera?,
    onStoreClick: (storeId: String) -> Unit,
    onMapClick: () -> Unit,
    onCameraMoved: (MapCamera) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnStoreClick by rememberUpdatedState(onStoreClick)
    val currentOnMapClick by rememberUpdatedState(onMapClick)
    val currentOnCameraMoved by rememberUpdatedState(onCameraMoved)

    val mapView = remember {
        Configuration.getInstance().userAgentValue = AppInfo.USER_AGENT

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            // Required attribution: "© OpenStreetMap contributors".
            overlays.add(CopyrightOverlay(context))
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)

            // After a rotation, continue where the user was looking.
            val start = initialCamera
                ?: myLocation?.let { MapCamera(it.latitude, it.longitude, MY_LOCATION_ZOOM) }
                ?: MapCamera(DEFAULT_LATITUDE, DEFAULT_LONGITUDE, DEFAULT_ZOOM)
            controller.setZoom(start.zoom)
            controller.setCenter(GeoPoint(start.latitude, start.longitude))
        }
    }

    val myLocationMarker = remember {
        Marker(mapView).apply {
            icon = ContextCompat.getDrawable(context, R.drawable.ic_my_location_dot)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            // Tapping your own location does nothing.
            setOnMarkerClickListener { _, _ -> true }
        }
    }

    // storeId -> marker, so markers are reused instead of recreated on every update.
    val storeMarkers = remember { mutableMapOf<String, Marker>() }

    // Whether the map already moved to the user's location (only once, not on every update).
    val centeredOnMe = remember { booleanArrayOf(initialCamera != null || myLocation != null) }

    DisposableEffect(lifecycle, mapView) {
        // Bottom overlay: only gets taps that didn't hit a marker.
        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                currentOnMapClick()
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        })
        mapView.overlays.add(0, tapOverlay)

        val cameraListener = object : MapListener {
            override fun onScroll(event: ScrollEvent): Boolean = reportCamera()
            override fun onZoom(event: ZoomEvent): Boolean = reportCamera()

            private fun reportCamera(): Boolean {
                val center = mapView.mapCenter
                currentOnCameraMoved(MapCamera(center.latitude, center.longitude, mapView.zoomLevelDouble))
                return false
            }
        }
        mapView.addMapListener(cameraListener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)

        onDispose {
            lifecycle.removeObserver(observer)
            mapView.removeMapListener(cameraListener)
            mapView.overlays.remove(tapOverlay)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        // MapView draws outside its bounds in Compose without clipping.
        modifier = modifier.clipToBounds(),
        update = { map ->
            // Store markers: remove the ones that are gone, add or move the others.
            val ids = stores.map { it.storeId }.toSet()
            storeMarkers.keys.filter { it !in ids }.forEach { id ->
                map.overlays.remove(storeMarkers.remove(id))
            }
            stores.forEach { store ->
                val marker = storeMarkers.getOrPut(store.storeId) {
                    Marker(map).apply {
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        // The store card is drawn in Compose instead of an info window.
                        setInfoWindow(null)
                        setOnMarkerClickListener { _, _ ->
                            currentOnStoreClick(store.storeId)
                            true
                        }
                        map.overlays.add(this)
                    }
                }
                marker.position = GeoPoint(store.latitude, store.longitude)
                marker.title = store.name
            }

            // Own location, drawn on top of the store markers.
            map.overlays.remove(myLocationMarker)
            if (myLocation != null) {
                val point = GeoPoint(myLocation.latitude, myLocation.longitude)
                myLocationMarker.position = point
                map.overlays.add(myLocationMarker)
                if (!centeredOnMe[0]) {
                    centeredOnMe[0] = true
                    map.controller.animateTo(point, MY_LOCATION_ZOOM, ANIMATION_MS)
                }
            }
            map.invalidate()
        }
    )
}
