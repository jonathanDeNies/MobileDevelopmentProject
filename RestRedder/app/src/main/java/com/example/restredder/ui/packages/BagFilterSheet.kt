package com.example.restredder.ui.packages

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.restredder.AppInfo
import com.example.restredder.R
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.model.StoreCategory
import com.example.restredder.ui.store.labelRes
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

/**
 * Bottom sheet to filter the bag list on maximum distance and store category (K6).
 * It only shows [draft] and reports changes: the choices themselves live in the ViewModel.
 * They are used once "Show X bags" is pressed; swiping the sheet away discards them.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BagFilterSheet(
    draft: BagFilters,
    matchCount: Int,
    origin: PlaceResult,
    pins: List<FilterPin>,
    onChange: (BagFilters) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.filter_title),
                    style = typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onChange(BagFilters()) }) {
                    Text(stringResource(R.string.filter_clear_all))
                }
            }

            val distanceLabel = stringResource(R.string.filter_distance_label)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    distanceLabel,
                    style = typography.titleSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (draft.hasDistanceLimit) {
                        stringResource(R.string.buyer_bag_distance_rounded, draft.maxDistanceKm)
                    } else {
                        stringResource(R.string.filter_any_distance)
                    },
                    style = typography.titleMedium,
                    color = colors.primary
                )
            }
            val mapDescription = if (draft.hasDistanceLimit) {
                stringResource(R.string.filter_map_description, draft.maxDistanceKm)
            } else {
                stringResource(R.string.filter_map_description_any)
            }
            DistanceMap(
                origin = origin,
                radiusKm = draft.maxDistanceKm,
                showCircle = draft.hasDistanceLimit,
                pins = pins,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .semantics { contentDescription = mapDescription }
            )
            Column {
                Slider(
                    value = draft.maxDistanceKm.toFloat(),
                    onValueChange = { onChange(draft.copy(maxDistanceKm = it.roundToInt())) },
                    valueRange = BagFilters.MIN_DISTANCE_KM.toFloat()..BagFilters.MAX_DISTANCE_KM.toFloat(),
                    // One stop per km between the two ends.
                    steps = BagFilters.MAX_DISTANCE_KM - BagFilters.MIN_DISTANCE_KM - 1,
                    modifier = Modifier.semantics { contentDescription = distanceLabel }
                )
                Row {
                    Text(
                        stringResource(R.string.buyer_bag_distance_rounded, BagFilters.MIN_DISTANCE_KM),
                        style = typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(R.string.filter_distance_max, BagFilters.MAX_DISTANCE_KM),
                        style = typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Text(
                stringResource(R.string.filter_category_label),
                style = typography.titleSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoreCategory.entries.forEach { category ->
                    val selected = category in draft.categories
                    FilterChip(
                        selected = selected,
                        onClick = { onChange(draft.toggle(category)) },
                        label = { Text(stringResource(category.labelRes())) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                        } else {
                            null
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.onPrimaryContainer,
                            selectedLeadingIconColor = colors.onPrimaryContainer
                        )
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        // Not when hiding was interrupted and the sheet is still open.
                        if (!sheetState.isVisible) onApply()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp)
            ) {
                Text(pluralStringResource(R.plurals.filter_show_bags, matchCount, matchCount))
            }
        }
    }
}

/**
 * Small, non-interactive map: the customer's location, a circle with the chosen radius and
 * one pin per store (green when it matches the filters, grey when it doesn't).
 * The zoom follows the radius so the circle always fits.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun DistanceMap(
    origin: PlaceResult,
    radiusKm: Int,
    showCircle: Boolean,
    pins: List<FilterPin>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val colors = MaterialTheme.colorScheme
    val circleFill = colors.primary.copy(alpha = 0.15f).toArgb()
    val circleLine = colors.primary.toArgb()
    val matchColor = colors.primary.toArgb()
    val otherColor = colors.outline.toArgb()
    val density = LocalDensity.current
    val circleWidthPx = with(density) { 2.dp.toPx() }
    val zoomPaddingPx = with(density) { 12.dp.roundToPx() }

    // The area to zoom to once the map has a size; zooming before the first layout does nothing.
    val pendingZoom = remember { arrayOfNulls<BoundingBox>(1) }

    val mapView = remember {
        Configuration.getInstance().userAgentValue = AppInfo.USER_AGENT

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            // Required attribution: "© OpenStreetMap contributors".
            overlays.add(CopyrightOverlay(context))
            setMultiTouchControls(false)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            // Display only: the slider sets the zoom.
            setOnTouchListener { _, _ -> true }
            controller.setCenter(GeoPoint(origin.latitude, origin.longitude))
            addOnFirstLayoutListener { _, _, _, _, _ ->
                pendingZoom[0]?.let { zoomToBoundingBox(it, false, zoomPaddingPx) }
            }
        }
    }

    val circle = remember {
        Polygon(mapView).apply { setInfoWindow(null) }
    }
    val myLocationMarker = remember {
        Marker(mapView).apply {
            icon = ContextCompat.getDrawable(context, R.drawable.ic_my_location_dot)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
        }
    }
    val pinIcons = remember(matchColor, otherColor) {
        fun tinted(color: Int) = ContextCompat.getDrawable(context, R.drawable.ic_filter_store_pin)
            ?.mutate()?.apply { setTint(color) }
        tinted(matchColor) to tinted(otherColor)
    }
    // storeId -> marker, so markers are reused when the filters change.
    val storeMarkers = remember { mutableMapOf<String, Marker>() }

    DisposableEffect(lifecycle, mapView) {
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
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        // MapView draws outside its bounds in Compose without clipping.
        modifier = modifier.clipToBounds(),
        update = { map ->
            val center = GeoPoint(origin.latitude, origin.longitude)
            val circlePoints = Polygon.pointsAsCircle(center, radiusKm * 1000.0)
            circle.points = circlePoints
            circle.fillPaint.color = circleFill
            circle.outlinePaint.color = circleLine
            circle.outlinePaint.strokeWidth = circleWidthPx

            val ids = pins.map { it.storeId }.toSet()
            storeMarkers.keys.filter { it !in ids }.forEach { storeMarkers.remove(it) }
            pins.forEach { pin ->
                val marker = storeMarkers.getOrPut(pin.storeId) {
                    Marker(map).apply {
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setInfoWindow(null)
                    }
                }
                marker.position = GeoPoint(pin.latitude, pin.longitude)
                marker.icon = if (pin.matches) pinIcons.first else pinIcons.second
            }
            myLocationMarker.position = center

            // Drawing order: circle, grey pins, matching pins, own location on top.
            map.overlays.removeAll { it is Polygon || it is Marker }
            if (showCircle) map.overlays.add(circle)
            pins.sortedBy { it.matches }.forEach { map.overlays.add(storeMarkers.getValue(it.storeId)) }
            map.overlays.add(myLocationMarker)

            val box = BoundingBox.fromGeoPoints(circlePoints)
            pendingZoom[0] = box
            if (map.isLayoutOccurred) map.zoomToBoundingBox(box, false, zoomPaddingPx)
            map.invalidate()
        }
    )
}
