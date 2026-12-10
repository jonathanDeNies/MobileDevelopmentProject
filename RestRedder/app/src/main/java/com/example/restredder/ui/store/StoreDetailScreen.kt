package com.example.restredder.ui.store

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Storefront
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.model.Store
import com.example.restredder.data.model.StoreCategory
import com.example.restredder.ui.components.Base64Image
import com.example.restredder.ui.components.MapPicker
import com.example.restredder.ui.components.PhotoViewerDialog
import com.example.restredder.ui.packages.BagListingCard
import com.example.restredder.ui.packages.BagPhotoBanner
import com.example.restredder.ui.packages.BagPickupWindow
import com.example.restredder.ui.packages.BagPrice

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreDetailScreen(
    onBack: () -> Unit,
    onBagClick: (bagId: String, origin: PlaceResult?) -> Unit,
    viewModel: StoreDetailViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(state.store?.name ?: stringResource(R.string.store_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                actions = {
                    if (state.store != null || state.isFavorite) {
                        IconButton(onClick = viewModel::toggleFavorite) {
                            if (state.isFavorite) {
                                Icon(
                                    Icons.Filled.Favorite,
                                    stringResource(R.string.favorite_remove),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(Icons.Outlined.FavoriteBorder, stringResource(R.string.favorite_add))
                            }
                        }
                    }
                },
                windowInsets = WindowInsets(0)
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val store = state.store
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.loadFailed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.store_detail_error), textAlign = TextAlign.Center)
                    TextButton(onClick = viewModel::load) { Text(stringResource(R.string.buyer_retry)) }
                }
                state.isUnavailable || store == null -> Text(
                    stringResource(R.string.store_detail_unavailable),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { StoreInfo(store, state.distanceKm) }
                    item {
                        Text(
                            stringResource(R.string.store_detail_bags),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    if (state.bags.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.store_detail_no_bags),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(state.bags, key = { it.id }) { bag ->
                        StoreBagCard(bag, onClick = { onBagClick(bag.id, viewModel.origin) })
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreInfo(store: Store, distanceKm: Double?) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val photoModifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(20.dp))

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (store.photoBase64.isNotBlank()) {
            var viewerOpen by rememberSaveable { mutableStateOf(false) }
            val photoDescription = stringResource(R.string.store_photo_description, store.name)
            Base64Image(store.photoBase64, photoDescription, photoModifier.clickable { viewerOpen = true })
            if (viewerOpen) {
                PhotoViewerDialog(store.photoBase64, photoDescription) { viewerOpen = false }
            }
        } else {
            Surface(photoModifier, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Storefront, null, Modifier.size(56.dp))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(store.name, style = typography.headlineSmall)
            Text(
                stringResource(StoreCategory.fromKey(store.category).labelRes()),
                style = typography.labelLarge,
                color = colors.secondary
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Place, null, Modifier.size(18.dp), tint = colors.secondary)
            Text(
                store.address.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.bag_detail_address_unknown),
                style = typography.bodyMedium
            )
        }
        distanceKm?.let { km ->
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

        MapPicker(
            selectedLatitude = store.latitude,
            selectedLongitude = store.longitude,
            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(20.dp)),
            interactive = false
        )

        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
private fun StoreBagCard(bag: Bag, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    BagListingCard(onClick = onClick) {
        BagPhotoBanner(bag)
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(bag.title, style = MaterialTheme.typography.titleMedium)
                BagPrice(bag)
            }
            HorizontalDivider(color = colors.outlineVariant)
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
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
