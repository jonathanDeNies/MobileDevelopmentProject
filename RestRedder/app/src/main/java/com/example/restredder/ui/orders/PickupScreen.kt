package com.example.restredder.ui.orders

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.data.model.Reservation
import com.example.restredder.ui.components.PickupCodeCard

/** Merchant screen: enter the customer's code, check the order, mark it as picked up (H6). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickupScreen(onBack: () -> Unit, viewModel: PickupViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pickup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                    }
                },
                windowInsets = WindowInsets(0)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val reservation = state.reservation
            when {
                reservation == null -> CodeEntry(
                    state, viewModel.typedCode, viewModel.isCodeComplete,
                    onCodeChange = viewModel::onCodeChange,
                    onCheck = viewModel::checkCode
                )
                state.isCollected -> PickupDone(reservation, onNext = viewModel::reset)
                else -> PickupCheck(
                    state, viewModel.code, reservation,
                    onConfirm = viewModel::confirmPickup,
                    onOtherCode = viewModel::reset
                )
            }
        }
    }
}

// Only changes what you see, not the typed text. Per character, so the length stays the same.
private val ShowInCapitals = VisualTransformation { text ->
    val capitals = text.text.map { it.uppercaseChar() }.joinToString("")
    TransformedText(AnnotatedString(capitals), OffsetMapping.Identity)
}

@Composable
private fun CodeEntry(
    state: PickupUiState,
    typedCode: String,
    isCodeComplete: Boolean,
    onCodeChange: (String) -> Unit,
    onCheck: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val check = {
        focusManager.clearFocus()
        onCheck()
    }
    Text(
        stringResource(R.string.pickup_instructions),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedTextField(
        value = typedCode,
        onValueChange = onCodeChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isBusy,
        label = { Text(stringResource(R.string.pickup_code_label)) },
        supportingText = { Text(stringResource(state.errorRes ?: R.string.pickup_code_hint)) },
        isError = state.errorRes != null,
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        // Same look as the code on the customer's phone, so they are easy to compare.
        textStyle = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 30.sp,
            letterSpacing = 4.sp,
            textAlign = TextAlign.Center
        ),
        visualTransformation = ShowInCapitals,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { check() })
    )
    ActionButton(
        R.string.pickup_check_button, state.isBusy,
        enabled = isCodeComplete && !state.isBusy,
        onClick = check
    )
}

@Composable
private fun PickupCheck(
    state: PickupUiState,
    code: String,
    reservation: Reservation,
    onConfirm: () -> Unit,
    onOtherCode: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    PickupCodeCard(code)
    OrderCard(reservation)
    state.warningRes?.let {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = colors.errorContainer,
            contentColor = colors.onErrorContainer
        ) {
            Text(stringResource(it), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
    state.errorRes?.let {
        Text(stringResource(it), color = colors.error, style = MaterialTheme.typography.bodyMedium)
    }
    ActionButton(R.string.pickup_confirm_button, state.isBusy, enabled = !state.isBusy, onClick = onConfirm)
    TextButton(onClick = onOtherCode, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.pickup_other_code))
    }
}

@Composable
private fun PickupDone(reservation: Reservation, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            Icons.Filled.CheckCircle, null, Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(stringResource(R.string.pickup_done_title), style = MaterialTheme.typography.headlineSmall)
    }
    OrderCard(reservation)
    Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.pickup_next_button))
    }
}

/** What to hand over: the bags, the store, the pickup time and the price. */
@Composable
private fun OrderCard(reservation: Reservation) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.my_orders_item, reservation.quantity, reservation.bagTitle),
                style = MaterialTheme.typography.titleLarge
            )
            InfoRow(Icons.Outlined.Storefront, reservation.storeName)
            pickupTime(reservation)?.let { InfoRow(Icons.Outlined.Schedule, it) }
            Text(
                stringResource(R.string.buyer_bag_price, reservation.totalPrice),
                style = MaterialTheme.typography.titleLarge,
                color = colors.primary
            )
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun pickupTime(reservation: Reservation): String? {
    val start = reservation.pickupStart?.toDate() ?: return null
    val end = reservation.pickupEnd?.toDate() ?: return null
    val context = LocalContext.current
    val timeFormat = DateFormat.getTimeFormat(context)
    return stringResource(
        R.string.bag_list_pickup, DateFormat.getDateFormat(context).format(start),
        timeFormat.format(start), timeFormat.format(end)
    )
}

@Composable
private fun ActionButton(
    @StringRes labelRes: Int,
    isBusy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        if (isBusy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(stringResource(labelRes))
        }
    }
}
