package com.example.restredder.ui.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.ui.components.AccountMenuButton
import com.example.restredder.ui.components.LocationAccess
import com.example.restredder.ui.components.rememberLocationPermission

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvailablePackagesScreen(
    onChooseLocation: () -> Unit,
    onBagClick: (bagId: String) -> Unit,
    onLogOut: () -> Unit,
    viewModel: AvailableBagsViewModel = viewModel()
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
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.available_packages_button)) },
                    actions = {
                        if (state.hasLocation) {
                            TextButton(onClick = onChooseLocation) {
                                Text(stringResource(R.string.buyer_change_location))
                            }
                        }
                        AccountMenuButton(onLogOut)
                    },
                    windowInsets = WindowInsets(0)
                )
                if (state.hasLocation) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (state.municipality.isNotBlank()) {
                                stringResource(R.string.buyer_bags_near_municipality, state.municipality)
                            } else {
                                stringResource(R.string.buyer_bags_near_you)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                        )
                        if (!state.isLoading && !state.loadFailed) {
                            FilterButton(state.filters.activeCount, onClick = viewModel::openFilters)
                        }
                    }
                }
                // The way back from a chosen spot to the device location.
                if (granted && state.isLocationPicked && !state.isFindingLocation) {
                    if (state.locationUnavailable) {
                        Text(
                            stringResource(R.string.buyer_location_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    TextButton(
                        onClick = viewModel::useDeviceLocation,
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Text(stringResource(R.string.buyer_use_device_location))
                    }
                }
            }
        }
    ) { padding ->
        val bags = state.bags
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.isFindingLocation || (state.hasLocation && state.isLoading) ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                !state.hasLocation -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val message = when {
                        state.locationUnavailable -> R.string.buyer_location_unavailable
                        permission.access == LocationAccess.BLOCKED -> R.string.location_permission_blocked
                        else -> R.string.location_permission_explanation
                    }
                    Text(stringResource(message), textAlign = TextAlign.Center)
                    Button(onClick = {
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
                state.loadFailed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.buyer_bags_error), textAlign = TextAlign.Center)
                    TextButton(onClick = viewModel::loadBags) { Text(stringResource(R.string.buyer_retry)) }
                }
                state.allBags.isEmpty() -> Text(
                    stringResource(R.string.buyer_bags_empty),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                // There are bags, but the filters hide all of them.
                bags.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.FilterAltOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.filter_no_matches), textAlign = TextAlign.Center)
                    Button(onClick = viewModel::clearFilters) {
                        Text(stringResource(R.string.filter_clear))
                    }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(bags, key = { it.bag.id }) { nearby ->
                        NearbyBagCard(nearby, onClick = { onBagClick(nearby.bag.id) })
                    }
                }
            }
        }
    }

    val draft = state.draft
    val origin = state.origin
    if (draft != null && origin != null) {
        BagFilterSheet(
            draft = draft,
            matchCount = state.draftMatchCount,
            origin = origin,
            pins = state.draftPins,
            onChange = viewModel::changeDraft,
            onApply = viewModel::applyDraft,
            onDismiss = viewModel::closeFilters
        )
    }
}

/** Opens the filter sheet; the badge shows how many filters are on. */
@Composable
private fun FilterButton(activeCount: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (activeCount > 0) Badge { Text(activeCount.toString()) } }) {
            Icon(Icons.Outlined.Tune, stringResource(R.string.filter_button))
        }
    }
}

@Composable
private fun NearbyBagCard(nearby: NearbyBag, onClick: () -> Unit) {
    val bag = nearby.bag
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    BagListingCard(onClick = onClick) {
        BagPhotoBanner(bag)
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    bag.storeName, style = typography.labelLarge, color = colors.secondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(bag.title, style = typography.titleMedium)
                BagPrice(bag)
            }
            HorizontalDivider(color = colors.outlineVariant)
            BagPickupWindow(bag)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rounded to whole km; the detail screen shows the exact distance.
                    val km = Math.round(nearby.distanceKm)
                    val distance = if (km < 1) stringResource(R.string.buyer_bag_distance_under_1)
                        else stringResource(R.string.buyer_bag_distance_rounded, km)
                    Icon(Icons.Outlined.Place, null, Modifier.size(18.dp), tint = colors.secondary)
                    Text(
                        if (nearby.city.isNotBlank()) {
                            stringResource(R.string.buyer_bag_city_distance, nearby.city, distance)
                        } else {
                            distance
                        },
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer
                ) {
                    Text(
                        stringResource(R.string.buyer_bag_remaining, bag.quantityLeft),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = typography.labelMedium
                    )
                }
            }
        }
    }
}
