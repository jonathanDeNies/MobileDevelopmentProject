package com.example.restredder.ui.map

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.ui.components.AccountMenuButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerMapScreen(
    onBack: () -> Unit,
    onViewStore: (storeId: String, origin: PlaceResult?) -> Unit,
    onLogOut: () -> Unit,
    viewModel: CustomerMapViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        // Precise or approximate is both fine.
        if (results.values.any { it }) viewModel.useDeviceLocation()
    }
    val hasPermission = permissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    // Only ask the device when permission was already given; asking for it needs a tap first.
    LaunchedEffect(Unit) {
        if (hasPermission && state.myLocation == null) viewModel.useDeviceLocation()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.map_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                actions = { AccountMenuButton(onLogOut) },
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
                        actionLabel = stringResource(R.string.buyer_retry),
                        onAction = viewModel::loadStores
                    )
                    !state.isLoading && state.stores.isEmpty() -> MapMessageCard(
                        text = stringResource(R.string.map_no_stores)
                    )
                }
                if (state.myLocation == null && !state.isFindingLocation) {
                    MapMessageCard(
                        text = stringResource(
                            if (state.locationUnavailable) R.string.map_location_unavailable
                            else R.string.map_location_explanation
                        ),
                        actionLabel = stringResource(
                            if (hasPermission) R.string.buyer_use_device_location
                            else R.string.location_permission_button
                        ),
                        onAction = {
                            if (hasPermission) viewModel.useDeviceLocation()
                            else permissionLauncher.launch(permissions)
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

@Composable
private fun MapMessageCard(
    text: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp)
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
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
