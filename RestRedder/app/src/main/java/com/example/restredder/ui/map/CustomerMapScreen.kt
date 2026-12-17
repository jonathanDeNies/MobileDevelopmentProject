package com.example.restredder.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.ui.components.AccountMenuButton
import com.example.restredder.ui.components.LocationAccess
import com.example.restredder.ui.components.rememberLocationPermission

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerMapScreen(
    onChooseLocation: () -> Unit,
    onViewStore: (storeId: String, origin: PlaceResult?) -> Unit,
    onLogOut: () -> Unit,
    viewModel: CustomerMapViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permission = rememberLocationPermission()
    val granted = permission.access == LocationAccess.GRANTED
    LaunchedEffect(granted) {
        if (granted) viewModel.loadDeviceLocationIfMissing()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.map_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (state.myLocation != null) {
                        TextButton(onClick = onChooseLocation) {
                            Text(stringResource(R.string.buyer_change_location))
                        }
                    }
                    AccountMenuButton(onLogOut)
                },
                windowInsets = WindowInsets(0)
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            StoresMap(
                stores = state.stores,
                myLocation = state.myLocation,
                initialCamera = viewModel.camera,
                onStoreClick = viewModel::onStoreClick,
                onMapClick = viewModel::clearSelection,
                onCameraMoved = viewModel::onCameraMoved,
                modifier = Modifier.fillMaxSize()
            )

            // Messages at the top of the map.
            Column(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    state.loadFailed -> MapMessageCard(
                        text = stringResource(R.string.map_stores_error),
                        actions = {
                            TextButton(onClick = viewModel::loadStores) {
                                Text(stringResource(R.string.buyer_retry))
                            }
                        }
                    )
                    !state.isLoading && state.stores.isEmpty() -> MapMessageCard(
                        text = stringResource(R.string.map_no_stores)
                    )
                }
                // The way back from a chosen spot to the device location.
                if (granted && state.isLocationPicked && !state.isFindingLocation) {
                    MapMessageCard(
                        text = stringResource(
                            if (state.locationUnavailable) R.string.map_location_unavailable
                            else R.string.map_location_picked
                        ),
                        actions = {
                            TextButton(onClick = viewModel::useDeviceLocation) {
                                Text(stringResource(R.string.buyer_use_device_location))
                            }
                        }
                    )
                }
                if (state.myLocation == null && !state.isFindingLocation) {
                    MapMessageCard(
                        text = stringResource(
                            when {
                                state.locationUnavailable -> R.string.map_location_unavailable
                                permission.access == LocationAccess.BLOCKED -> R.string.map_location_blocked
                                else -> R.string.map_location_explanation
                            }
                        ),
                        actions = {
                            TextButton(onClick = {
                                if (granted) viewModel.useDeviceLocation() else permission.request()
                            }) {
                                Text(stringResource(when (permission.access) {
                                    LocationAccess.GRANTED -> R.string.buyer_use_device_location
                                    LocationAccess.CAN_ASK -> R.string.location_permission_button
                                    LocationAccess.BLOCKED -> R.string.location_open_settings
                                }))
                            }
                            TextButton(onClick = onChooseLocation) {
                                Text(stringResource(R.string.buyer_choose_location))
                            }
                        }
                    )
                }
            }

            if (state.isLoading || state.isFindingLocation) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }

            state.selectedStore?.let { store ->
                SelectedStoreCard(
                    store = store,
                    onView = { onViewStore(store.storeId, state.myLocation) },
                    isFavorite = store.storeId in state.favoriteIds,
                    onToggleFavorite = { viewModel.toggleFavorite(store) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapMessageCard(
    text: String,
    actions: (@Composable FlowRowScope.() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            if (actions != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    content = actions
                )
            }
        }
    }
}

/** Shown after tapping a marker: store name and the "View" button (K4). */
@Composable
private fun SelectedStoreCard(
    store: StoreMarker,
    onView: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Storefront, null, Modifier.size(28.dp), tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(
                    store.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    pluralStringResource(R.plurals.map_bags_left, store.bagsLeft, store.bagsLeft),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            Button(onClick = onView) { Text(stringResource(R.string.map_view_store)) }
            IconButton(onClick = onToggleFavorite) {
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        stringResource(R.string.favorite_remove),
                        tint = colors.primary
                    )
                } else {
                    Icon(Icons.Outlined.FavoriteBorder, stringResource(R.string.favorite_add))
                }
            }
        }
    }
}
