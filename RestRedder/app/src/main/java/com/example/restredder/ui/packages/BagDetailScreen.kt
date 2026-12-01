package com.example.restredder.ui.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.ui.components.Base64Image
import com.example.restredder.ui.components.MapPicker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BagDetailScreen(
    onBack: () -> Unit,
    viewModel: BagDetailViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bag_detail_title)) },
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
            val bag = state.bag
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.loadFailed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.bag_detail_error), textAlign = TextAlign.Center)
                    TextButton(onClick = viewModel::load) { Text(stringResource(R.string.buyer_retry)) }
                }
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
            Base64Image(bag.photoBase64, null, photoModifier)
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BagPickupWindow(bag)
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
