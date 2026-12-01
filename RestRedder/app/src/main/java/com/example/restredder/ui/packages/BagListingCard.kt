package com.example.restredder.ui.packages

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.ui.components.Base64Image

@Composable
internal fun BagListingCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = CardDefaults.outlinedCardBorder()
    if (onClick != null) {
        Card(onClick, Modifier.fillMaxWidth(), shape = shape, colors = colors, border = border) { content() }
    } else {
        Card(Modifier.fillMaxWidth(), shape = shape, colors = colors, border = border) { content() }
    }
}

@Composable
internal fun BagPhotoBanner(bag: Bag) {
    if (bag.photoBase64.isNotBlank()) {
        Base64Image(
            bag.photoBase64,
            stringResource(R.string.bag_photo_preview),
            Modifier.fillMaxWidth().height(150.dp)
        )
    }
}

@Composable
internal fun BagPrice(bag: Bag) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.buyer_bag_price, bag.price),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            stringResource(R.string.buyer_bag_price, bag.originalValue),
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = TextDecoration.LineThrough,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun BagPickupWindow(bag: Bag) {
    val start = bag.pickupStart?.toDate() ?: return
    val end = bag.pickupEnd?.toDate() ?: return
    val context = LocalContext.current
    val dateFormat = DateFormat.getDateFormat(context)
    val timeFormat = DateFormat.getTimeFormat(context)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(
            stringResource(
                R.string.bag_list_pickup, dateFormat.format(start),
                timeFormat.format(start), timeFormat.format(end)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
