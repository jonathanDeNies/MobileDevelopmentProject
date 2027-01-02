package com.example.restredder.ui.packages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.ui.components.Base64Image
import com.example.restredder.ui.components.PhotoViewerDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreBagsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: StoreBagsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(state.storeName ?: stringResource(R.string.store_bags_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                windowInsets = WindowInsets(0)
            )
        },
        floatingActionButton = {
            if (state.storeName != null) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.publish_bag_title)) }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val error = state.errorRes
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Text(
                    stringResource(error),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    color = MaterialTheme.colorScheme.error
                )
                state.bags.isEmpty() -> Text(
                    stringResource(R.string.store_bags_empty),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.bags, key = { it.id }) { bag ->
                        BagCard(
                            bag = bag,
                            // Loaded, but not in the map: no reservations.
                            reservations = state.reservationCounts?.let { it[bag.id] ?: 0 },
                            reservationsFailed = state.reservationsFailed,
                            onEdit = { onEdit(bag.id) },
                            onAction = { action -> viewModel.requestAction(bag, action) }
                        )
                    }
                }
            }
        }
    }

    state.pendingAction?.let { pending ->
        val action = pending.action
        AlertDialog(
            onDismissRequest = viewModel::dismissAction,
            title = { Text(stringResource(action.title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(action.message, pending.bag.title))
                    if (state.isUpdating) CircularProgressIndicator()
                    state.actionErrorRes?.let {
                        Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmAction, enabled = !state.isUpdating) {
                    Text(
                        stringResource(action.label),
                        color = if (action == BagAction.DELETE && !state.isUpdating)
                            MaterialTheme.colorScheme.error else Color.Unspecified
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAction, enabled = !state.isUpdating) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

/**
 * The numbers of one bag side by side: reservations (H5), reserved bags and bags left.
 * [reservations] is null while loading or when that failed.
 */
@Composable
private fun BagStats(bag: Bag, reservations: Int?, reservationsFailed: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.primary.copy(alpha = 0.08f),
            contentColor = colors.onSurface
        ) {
            Row(
                // Min: the dividers become as tall as the numbers.
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BagStat(
                    value = reservations?.toString() ?: stringResource(R.string.bag_stat_unknown),
                    label = stringResource(R.string.bag_stat_reservations),
                    highlighted = reservations != null && reservations > 0,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(color = colors.outlineVariant)
                BagStat(
                    value = stringResource(
                        R.string.bag_stat_reserved_of_total,
                        bag.quantityTotal - bag.quantityLeft, bag.quantityTotal
                    ),
                    label = stringResource(R.string.bag_stat_reserved),
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(color = colors.outlineVariant)
                BagStat(
                    value = bag.quantityLeft.toString(),
                    label = stringResource(R.string.bag_stat_left),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (reservationsFailed) {
            Text(
                stringResource(R.string.bag_reservations_error),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error
            )
        }
    }
}

@Composable
private fun BagStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Column(
        // Screen readers read the number and its label together.
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) colors.primary else colors.onSurface
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BagCard(
    bag: Bag,
    reservations: Int?,
    reservationsFailed: Boolean,
    onEdit: () -> Unit,
    onAction: (BagAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var menuOpen by remember { mutableStateOf(false) }
    var viewerOpen by rememberSaveable { mutableStateOf(false) }
    BagListingCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val thumbnailShape = RoundedCornerShape(14.dp)
                if (bag.photoBase64.isNotBlank()) {
                    val photoDescription = stringResource(R.string.bag_photo_preview)
                    Base64Image(
                        bag.photoBase64,
                        photoDescription,
                        Modifier.size(72.dp).clip(thumbnailShape).clickable { viewerOpen = true }
                    )
                    if (viewerOpen) {
                        PhotoViewerDialog(bag.photoBase64, photoDescription) { viewerOpen = false }
                    }
                } else {
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = thumbnailShape,
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.ShoppingBag, null, Modifier.size(28.dp))
                        }
                    }
                }
                Text(bag.title, Modifier.weight(1f), style = typography.titleMedium)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (bag.active) colors.primaryContainer else colors.secondaryContainer,
                    contentColor = if (bag.active) colors.onPrimaryContainer else colors.onSecondaryContainer
                ) {
                    Text(
                        stringResource(if (bag.active) R.string.bag_online else R.string.bag_offline),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = typography.labelMedium
                    )
                }
            }
            if (bag.description.isNotBlank()) {
                Text(bag.description, style = typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            BagPrice(bag)
            BagPickupWindow(bag)
            BagStats(bag, reservations, reservationsFailed)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // FlowRow: with a large font the second button moves to the next line.
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.bag_edit))
                    }
                    if (!bag.active) {
                        OutlinedButton(
                            onClick = { onAction(BagAction.PUT_ONLINE) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                            border = BorderStroke(1.dp, colors.primary)
                        ) {
                            Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.bag_put_online))
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.bag_more_actions, bag.title))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = colors.surface
                    ) {
                        if (bag.active) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.bag_take_offline)) },
                                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null) },
                                onClick = {
                                    menuOpen = false
                                    onAction(BagAction.TAKE_OFFLINE)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.bag_delete), color = colors.error) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = colors.error) },
                            onClick = {
                                menuOpen = false
                                onAction(BagAction.DELETE)
                            }
                        )
                    }
                }
            }
        }
    }
}
