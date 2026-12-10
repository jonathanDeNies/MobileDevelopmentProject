package com.example.restredder.ui.orders

import android.text.format.DateFormat
import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.local.ReservationEntity
import com.example.restredder.data.model.Reservation
import com.example.restredder.ui.components.AccountMenuButton
import com.example.restredder.ui.components.PickupCodeRow
import com.example.restredder.ui.packages.BagListingCard
import java.util.Date
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyOrdersScreen(
    onBack: () -> Unit,
    onLogOut: () -> Unit,
    viewModel: MyOrdersViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableStateOf(OrdersTab.ACTIVE) }

    val messageRes = state.messageRes
    LaunchedEffect(messageRes) {
        if (messageRes == null) return@LaunchedEffect
        val message = resources.getString(messageRes)
        // Own scope: clearing the message below must not cancel the snackbar.
        scope.launch { snackbarHostState.showSnackbar(message) }
        viewModel.onMessageShown()
    }

    state.confirmCancel?.let { order ->
        CancelDialog(order, onConfirm = viewModel::confirmCancel, onDismiss = viewModel::dismissCancel)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_orders_title)) },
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
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.isLoading) {
                Box(Modifier.fillMaxSize()) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                return@Column
            }
            if (state.isOffline) {
                OfflineBanner(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
            OrdersTabRow(selectedTab, onSelect = { selectedTab = it })
            OrdersList(
                tab = selectedTab,
                state = state,
                onCancel = viewModel::askCancel
            )
        }
    }
}

/** The tabs, left to right. The screen opens on [ACTIVE]. */
private enum class OrdersTab(@StringRes val labelRes: Int, @StringRes val emptyRes: Int) {
    ALL(R.string.my_orders_tab_all, R.string.my_orders_empty),
    ACTIVE(R.string.my_orders_active, R.string.my_orders_empty_active),
    PAST(R.string.my_orders_past, R.string.my_orders_empty_past),
    CANCELLED(R.string.my_orders_tab_cancelled, R.string.my_orders_empty_cancelled)
}

@Composable
private fun OrdersTabRow(selected: OrdersTab, onSelect: (OrdersTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = colors.background
    ) {
        OrdersTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                selectedContentColor = colors.primary,
                unselectedContentColor = colors.onSurfaceVariant,
                text = { Text(stringResource(tab.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
private fun OrdersList(tab: OrdersTab, state: MyOrdersUiState, onCancel: (ReservationEntity) -> Unit) {
    val isEmpty = when (tab) {
        OrdersTab.ALL -> state.isEmpty
        OrdersTab.ACTIVE -> state.active.isEmpty()
        OrdersTab.PAST -> state.past.isEmpty()
        OrdersTab.CANCELLED -> state.cancelled.isEmpty()
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isEmpty) {
            item(key = "empty") {
                Text(
                    stringResource(tab.emptyRes),
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@LazyColumn
        }
        val showActive = tab == OrdersTab.ALL || tab == OrdersTab.ACTIVE
        if (showActive && state.active.isNotEmpty()) {
            if (tab == OrdersTab.ALL) item(key = "active_header") { SectionHeader(R.string.my_orders_active) }
            items(state.active, key = { it.order.id }) { item ->
                OrderCard(
                    item = item,
                    isActive = true,
                    isCancelling = state.cancellingId == item.order.id,
                    onCancel = { onCancel(item.order) }
                )
            }
        }
        val others = when (tab) {
            OrdersTab.ALL -> state.earlier
            OrdersTab.PAST -> state.past
            OrdersTab.CANCELLED -> state.cancelled
            OrdersTab.ACTIVE -> emptyList()
        }
        if (others.isNotEmpty()) {
            if (tab == OrdersTab.ALL) item(key = "earlier_header") { SectionHeader(R.string.my_orders_earlier) }
            items(others, key = { it.order.id }) { item ->
                OrderCard(item = item, isActive = false, isCancelling = false, onCancel = {})
            }
        }
    }
}

@Composable
private fun OfflineBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(18.dp))
            Text(stringResource(R.string.my_orders_offline), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SectionHeader(titleRes: Int) {
    Text(
        stringResource(titleRes),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun OrderCard(
    item: OrderItem,
    isActive: Boolean,
    isCancelling: Boolean,
    onCancel: () -> Unit
) {
    val order = item.order
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    BagListingCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    order.storeName,
                    style = typography.labelLarge,
                    color = colors.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(order.status)
            }
            Text(
                stringResource(R.string.my_orders_item, order.quantity, order.bagTitle),
                style = typography.titleMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = colors.secondary)
                Text(
                    orderTime(order),
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.buyer_bag_price, order.totalPrice),
                    style = typography.titleMedium,
                    color = if (isActive) colors.primary else colors.onSurfaceVariant
                )
            }
            // Only while it can still be picked up; older reservations have no code.
            if (isActive) order.pickupCode?.let { PickupCodeRow(it, Modifier.padding(vertical = 6.dp)) }
            if (isActive) CancelSection(order, item.canCancel, isCancelling, onCancel)
        }
    }
}

/** Pickup window, or the reservation date for old reservations without one. */
@Composable
private fun orderTime(order: ReservationEntity): String {
    val context = LocalContext.current
    val dateFormat = DateFormat.getDateFormat(context)
    val timeFormat = DateFormat.getTimeFormat(context)
    val start = order.pickupStartMillis
    val end = order.pickupEndMillis
    return when {
        start != null && end != null -> stringResource(
            R.string.bag_list_pickup, dateFormat.format(Date(start)),
            timeFormat.format(Date(start)), timeFormat.format(Date(end))
        )
        order.createdAtMillis != null ->
            stringResource(R.string.my_orders_reserved_on, dateFormat.format(Date(order.createdAtMillis)))
        else -> stringResource(R.string.my_orders_time_unknown)
    }
}

@Composable
private fun StatusChip(status: String) {
    val colors = MaterialTheme.colorScheme
    // RestRedder palette: honey = waiting for pickup, green = done, neutral = cancelled.
    val (labelRes, container, content) = when (status) {
        Reservation.STATUS_PICKED_UP ->
            Triple(R.string.order_status_picked_up, colors.primaryContainer, colors.onPrimaryContainer)
        Reservation.STATUS_CANCELLED ->
            Triple(R.string.order_status_cancelled, colors.surfaceVariant, colors.onSurfaceVariant)
        else ->
            Triple(R.string.order_status_reserved, colors.tertiaryContainer, colors.onTertiaryContainer)
    }
    StatusChipSurface(stringResource(labelRes), container, content)
}

@Composable
private fun StatusChipSurface(label: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(50), color = container, contentColor = content) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/** Cancel button with the deadline, or a note once pickup has started. */
@Composable
private fun CancelSection(
    order: ReservationEntity,
    canCancel: Boolean,
    isCancelling: Boolean,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    if (!canCancel) {
        Text(
            stringResource(R.string.cancel_pickup_started),
            style = typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        return
    }
    val start = order.pickupStartMillis ?: return
    val timeFormat = DateFormat.getTimeFormat(LocalContext.current)
    Text(
        stringResource(R.string.cancel_until, timeFormat.format(Date(start))),
        style = typography.bodySmall,
        color = colors.onSurfaceVariant
    )
    OutlinedButton(
        onClick = onCancel,
        enabled = !isCancelling,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error)
    ) {
        if (isCancelling) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Text(stringResource(R.string.cancel_reservation_button))
        }
    }
}

@Composable
private fun CancelDialog(order: ReservationEntity, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.EventBusy, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.cancel_dialog_title)) },
        text = {
            Text(
                stringResource(R.string.cancel_dialog_message, order.quantity, order.bagTitle, order.storeName)
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.cancel_reservation_button), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_keep)) }
        }
    )
}
