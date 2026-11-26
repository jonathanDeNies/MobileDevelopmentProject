package com.example.restredder.ui.packages

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.Bag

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
                    Text(stringResource(action.label))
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

@Composable
private fun BagCard(bag: Bag, onEdit: () -> Unit, onAction: (BagAction) -> Unit) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(bag.title, style = MaterialTheme.typography.titleMedium)
            Text(bag.description, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.bag_list_price, bag.price, bag.originalValue))
            Text(stringResource(R.string.bag_list_quantity, bag.quantityLeft, bag.quantityTotal))
            val start = bag.pickupStart?.toDate()
            val end = bag.pickupEnd?.toDate()
            if (start != null && end != null) {
                val dateFormat = DateFormat.getDateFormat(context)
                val timeFormat = DateFormat.getTimeFormat(context)
                Text(stringResource(R.string.bag_list_pickup, dateFormat.format(start),
                    timeFormat.format(start), timeFormat.format(end)))
            }
            if (bag.active) {
                TextButton(onClick = onEdit) { Text(stringResource(R.string.bag_edit)) }
                TextButton(onClick = { onAction(BagAction.TAKE_OFFLINE) }) {
                    Text(stringResource(R.string.bag_take_offline))
                }
            } else {
                Text(stringResource(R.string.bag_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { onAction(BagAction.PUT_ONLINE) }) {
                    Text(stringResource(R.string.bag_put_online))
                }
            }
            TextButton(onClick = { onAction(BagAction.DELETE) }) {
                Text(stringResource(R.string.bag_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
