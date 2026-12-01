package com.example.restredder.ui.orders

import android.text.format.DateFormat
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
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.local.ReservationEntity
import com.example.restredder.data.model.Reservation
import com.example.restredder.ui.packages.BagListingCard
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyOrdersScreen(
    onBack: () -> Unit,
    viewModel: MyOrdersViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_orders_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                windowInsets = WindowInsets(0)
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.isOffline) {
                        item(key = "offline") { OfflineBanner() }
                    }
                    if (state.isEmpty) {
                        item(key = "empty") {
                            Text(
                                stringResource(R.string.my_orders_empty),
                                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.active.isNotEmpty()) {
                        item(key = "active_header") { SectionHeader(R.string.my_orders_active) }
                        items(state.active, key = { it.id }) { OrderCard(it, isActive = true) }
                    }
                    if (state.past.isNotEmpty()) {
                        item(key = "past_header") { SectionHeader(R.string.my_orders_past) }
                        items(state.past, key = { it.id }) { OrderCard(it, isActive = false) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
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
private fun OrderCard(order: ReservationEntity, isActive: Boolean) {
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
