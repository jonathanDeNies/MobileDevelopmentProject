package com.example.restredder.ui.packages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.ui.components.Base64Image
import com.example.restredder.ui.components.MapPicker
import com.example.restredder.ui.components.PhotoViewerDialog
import com.example.restredder.ui.components.PickupCodeCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BagDetailScreen(
    onBack: () -> Unit,
    onSoldOut: () -> Unit,
    onOpenOrders: () -> Unit,
    viewModel: BagDetailViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val bag = state.bag
    val canReserve = !state.isLoading && !state.loadFailed && !state.isUnavailable &&
        !state.showReservedDialog && bag != null
    val reserved = state.reserved
    if (reserved != null) {
        ReservedDialog(
            info = reserved,
            bag = bag,
            onOpenOrders = {
                viewModel.dismissReserved()
                onOpenOrders()
            },
            onDone = viewModel::dismissReserved,
            onLastBagsOk = onSoldOut
        )
    } else if (state.showSoldOutDialog && bag != null) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.sold_out_title)) },
            text = { Text(stringResource(R.string.sold_out_message, bag.title)) },
            confirmButton = {
                TextButton(onClick = onSoldOut) { Text(stringResource(R.string.sold_out_ok)) }
            }
        )
    }
    if (state.reserve.isSheetOpen && bag != null) {
        ReserveSheet(
            bag = bag,
            state = state.reserve,
            onDismiss = viewModel::closeReserveSheet,
            onChangeQuantity = viewModel::changeQuantity,
            onConfirm = viewModel::reserve
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (canReserve) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = viewModel::openReserveSheet,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp)
                    ) {
                        Text(stringResource(R.string.reserve_button))
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bag_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                actions = {
                    if (state.store != null || state.isStoreFavorite) {
                        val storeName = state.store?.name ?: bag?.storeName.orEmpty()
                        val isFavorite = state.isStoreFavorite
                        val message = stringResource(
                            if (isFavorite) R.string.bag_store_favorite_removed else R.string.bag_store_favorite_added,
                            storeName
                        )
                        val description = stringResource(
                            if (isFavorite) R.string.bag_store_favorite_remove_description
                            else R.string.bag_store_favorite_add_description,
                            storeName
                        )
                        TextButton(
                            onClick = {
                                viewModel.toggleStoreFavorite()
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(message)
                                }
                            },
                            modifier = Modifier.semantics { contentDescription = description }
                        ) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                null,
                                Modifier.size(18.dp),
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (isFavorite) R.string.bag_store_favorite_saved else R.string.bag_store_favorite_add
                                )
                            )
                        }
                    }
                },
                windowInsets = WindowInsets(0)
            )
        }
    ) { padding ->
        // Blurred behind the sold-out and pickup code popups.
        val blurred = state.showSoldOutDialog || state.showReservedDialog
        Box(
            Modifier.padding(padding).fillMaxSize()
                .then(if (blurred) Modifier.blur(8.dp) else Modifier)
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.loadFailed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.bag_detail_error), textAlign = TextAlign.Center)
                    TextButton(onClick = viewModel::load) { Text(stringResource(R.string.buyer_retry)) }
                }
                // Sold out while open: keep the details visible behind the popup.
                state.isSoldOut && bag != null -> BagDetailContent(bag, state)
                state.isUnavailable || bag == null -> Text(
                    stringResource(R.string.bag_detail_unavailable),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center
                )
                else -> BagDetailContent(bag, state)
            }
        }
    }
}

/**
 * Shown right after reserving, with the code to show in the store.
 * The customer who took the last bags goes back to the list with OK.
 */
@Composable
private fun ReservedDialog(
    info: ReservedInfo,
    bag: Bag?,
    onOpenOrders: () -> Unit,
    onDone: () -> Unit,
    onLastBagsOk: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Outlined.ConfirmationNumber, null, tint = MaterialTheme.colorScheme.tertiary) },
        title = {
            Text(stringResource(if (info.lastBags) R.string.last_bags_title else R.string.reserved_title))
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    stringResource(R.string.reserved_message, info.quantity, bag?.title.orEmpty()),
                    textAlign = TextAlign.Center
                )
                PickupCodeCard(info.pickupCode)
                if (bag != null) BagPickupWindow(bag)
                Text(
                    stringResource(R.string.reserved_find_in_orders),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            if (info.lastBags) {
                TextButton(onClick = onLastBagsOk) { Text(stringResource(R.string.sold_out_ok)) }
            } else {
                TextButton(onClick = onDone) { Text(stringResource(R.string.reserved_done)) }
            }
        },
        dismissButton = {
            if (!info.lastBags) {
                TextButton(onClick = onOpenOrders) { Text(stringResource(R.string.my_orders_button)) }
            }
        }
    )
}

@Composable
private fun BagDetailContent(bag: Bag, state: BagDetailUiState) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val photoModifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp))

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (bag.photoBase64.isNotBlank()) {
            var viewerOpen by rememberSaveable { mutableStateOf(false) }
            val photoDescription = stringResource(R.string.bag_photo_preview)
            Base64Image(bag.photoBase64, photoDescription, photoModifier.clickable { viewerOpen = true })
            if (viewerOpen) {
                PhotoViewerDialog(bag.photoBase64, photoDescription) { viewerOpen = false }
            }
        } else {
            Surface(photoModifier, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.ShoppingBag, null, Modifier.size(56.dp))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(bag.storeName, style = typography.labelLarge, color = colors.secondary)
            Text(bag.title, style = typography.headlineSmall)
            BagPrice(bag)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BagPickupWindow(bag)
            // Own line: next to a long pickup time it was squeezed to zero width.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.ShoppingBag, null, Modifier.size(18.dp), tint = colors.secondary)
                Text(
                    pluralStringResource(R.plurals.bag_detail_left, bag.quantityLeft, bag.quantityLeft),
                    style = typography.titleSmall,
                    color = colors.primary
                )
            }
        }

        if (bag.description.isNotBlank()) {
            HorizontalDivider(color = colors.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.bag_detail_description), style = typography.titleSmall)
                Text(bag.description, style = typography.bodyMedium)
            }
        }

        HorizontalDivider(color = colors.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.bag_detail_where), style = typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Place, null, Modifier.size(18.dp), tint = colors.secondary)
                Text(
                    state.store?.address?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.bag_detail_address_unknown),
                    style = typography.bodyMedium
                )
            }
            state.distanceKm?.let { km ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.NearMe, null, Modifier.size(18.dp), tint = colors.secondary)
                    Text(
                        stringResource(R.string.bag_detail_distance, km),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        val latitude = state.storeLatitude
        val longitude = state.storeLongitude
        if (latitude != null && longitude != null) {
            MapPicker(
                selectedLatitude = latitude,
                selectedLongitude = longitude,
                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(20.dp)),
                interactive = false
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReserveSheet(
    bag: Bag,
    state: ReserveUiState,
    onDismiss: () -> Unit,
    onChangeQuantity: (Int) -> Unit,
    onConfirm: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.reserve_sheet_title, bag.title), style = typography.titleLarge)
                Text(
                    stringResource(R.string.buyer_bag_remaining, bag.quantityLeft),
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                BagPickupWindow(bag)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = { onChangeQuantity(-1) },
                    enabled = !state.isReserving && state.quantity > 1
                ) {
                    Icon(Icons.Filled.Remove, stringResource(R.string.reserve_fewer))
                }
                Text(
                    state.quantity.toString(),
                    style = typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 40.dp)
                )
                FilledTonalIconButton(
                    onClick = { onChangeQuantity(1) },
                    enabled = !state.isReserving && state.quantity < bag.quantityLeft
                ) {
                    Icon(Icons.Filled.Add, stringResource(R.string.reserve_more))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.reserve_total), style = typography.bodyLarge)
                Text(
                    stringResource(R.string.buyer_bag_price, bag.price * state.quantity),
                    style = typography.titleMedium,
                    color = colors.primary
                )
            }

            val message = when {
                state.errorRes != null -> stringResource(state.errorRes)
                state.quantityLowered -> stringResource(R.string.reserve_quantity_lowered)
                else -> null
            }
            message?.let {
                Text(it, style = typography.bodyMedium, color = colors.error)
            }

            Button(
                onClick = onConfirm,
                enabled = !state.isReserving,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                if (state.isReserving) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Text(pluralStringResource(R.plurals.reserve_confirm, state.quantity, state.quantity))
                }
            }
        }
    }
}
