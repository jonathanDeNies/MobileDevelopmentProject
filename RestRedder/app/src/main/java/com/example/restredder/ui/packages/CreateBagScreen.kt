package com.example.restredder.ui.packages

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.ui.components.PhotoCard
import com.example.restredder.ui.components.rememberPhotoPicker
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateBagScreen(onBack: () -> Unit, viewModel: CreateBagViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val openPhotoSheet = rememberPhotoPicker(viewModel)
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var originalValue by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var pickupStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickupEnd by rememberSaveable { mutableStateOf<Int?>(null) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    val action = if (viewModel.isEditing) R.string.bag_edit else R.string.publish_bag_title

    LaunchedEffect(state.existingBag) {
        val bag = state.existingBag
        if (!initialized && bag != null) {
            title = bag.title
            description = bag.description
            price = java.math.BigDecimal.valueOf(bag.price).stripTrailingZeros().toPlainString()
            originalValue = java.math.BigDecimal.valueOf(bag.originalValue).stripTrailingZeros().toPlainString()
            quantity = bag.quantityTotal.toString()
            pickupStart = bag.pickupStart?.toDate()?.let { minutesOnDate(it) }
            pickupEnd = bag.pickupEnd?.toDate()?.let { minutesOnDate(it) }
            initialized = true
        }
    }

    BackHandler(enabled = state.isPublishing) {}
    LaunchedEffect(state.isPublished) {
        if (state.isPublished) {
            val message = if (viewModel.isEditing) R.string.bag_updated else R.string.bag_published
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(action)) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !state.isPublishing) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                return@Column
            }
            if (viewModel.isEditing && !initialized) {
                state.errorRes?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                return@Column
            }
            val enabled = !state.isPublishing
            if (state.existingBag?.active == false) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        stringResource(R.string.bag_edit_offline_notice),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            PhotoCard(
                photoBase64 = state.photoBase64,
                isProcessing = state.isProcessingPhoto,
                addTitle = R.string.bag_add_photo_title,
                addSubtitle = R.string.bag_add_photo_subtitle,
                previewDescription = R.string.bag_photo_preview,
                onClick = openPhotoSheet,
                onRemove = viewModel::removePhoto,
                enabled = enabled
            )
            state.photoErrorRes?.let {
                Text(
                    text = stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            BagField(R.string.bag_title, title, { title = it }, enabled)
            BagField(R.string.bag_description, description, { description = it }, enabled, multiline = true)
            BagField(R.string.bag_price, price, { price = it }, enabled, KeyboardType.Decimal)
            BagField(
                R.string.bag_original_value, originalValue, { originalValue = it }, enabled,
                KeyboardType.Decimal
            )
            BagField(R.string.bag_quantity, quantity, { quantity = it }, enabled, KeyboardType.Number)
            val pickupHint = if (viewModel.isEditing) R.string.bag_edit_pickup_hint
                else R.string.bag_pickup_hint
            Text(stringResource(pickupHint), style = MaterialTheme.typography.bodyMedium)
            PickupTimeButton(
                label = R.string.bag_pickup_start,
                minutes = pickupStart,
                enabled = enabled,
                onTimeSelected = { start ->
                    pickupStart = start
                    if (pickupEnd?.let { it <= start } == true) pickupEnd = null
                }
            )
            PickupTimeButton(
                label = R.string.bag_pickup_end,
                minutes = pickupEnd,
                enabled = enabled && pickupStart != null,
                after = pickupStart,
                onTimeSelected = { pickupEnd = it }
            )

            state.errorRes?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error)
            }
            if (state.isPublishing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    viewModel.publish(
                        BagForm(
                            title = title,
                            description = description,
                            price = price,
                            originalValue = originalValue,
                            quantity = quantity,
                            pickupStart = pickupStart,
                            pickupEnd = pickupEnd
                        )
                    )
                },
                enabled = enabled && !state.isProcessingPhoto && (
                    (pickupStart != null && pickupEnd != null) ||
                        (viewModel.isEditing && pickupStart == null && pickupEnd == null)
                    ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (viewModel.isEditing) R.string.bag_save_changes else action))
            }
        }
    }
}

// Width of the Material time picker's clock; wider text would stretch the dialog.
private val CLOCK_WIDTH = 256.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickupTimeButton(
    @StringRes label: Int,
    minutes: Int?,
    enabled: Boolean,
    after: Int? = null,
    onTimeSelected: (Int) -> Unit
) {
    var isPickerOpen by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(label)
    OutlinedButton(
        onClick = { isPickerOpen = true },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (minutes == null) title else stringResource(
                R.string.bag_pickup_time_format, title,
                minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR
            )
        )
    }

    if (isPickerOpen) {
        val today = Calendar.getInstance()
        val currentMinutes = today.get(Calendar.HOUR_OF_DAY) * MINUTES_PER_HOUR +
            today.get(Calendar.MINUTE)
        val initialMinutes = minutes ?: if (after == null) currentMinutes else {
            (maxOf(after, currentMinutes) + 1).coerceAtMost(24 * MINUTES_PER_HOUR - 1)
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialMinutes / MINUTES_PER_HOUR,
            initialMinute = initialMinutes % MINUTES_PER_HOUR,
            is24Hour = true
        )
        val selected = pickerState.hour * MINUTES_PER_HOUR + pickerState.minute
        val selectedTime = pickupTimeToday(selected, today)
        val isValid = selectedTime != null &&
            (after == null || (selected > after && selectedTime.after(today.time)))

        TimePickerDialog(
            onDismissRequest = { isPickerOpen = false },
            title = { Text(title) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeSelected(selected)
                        isPickerOpen = false
                    },
                    enabled = isValid
                ) {
                    Text(stringResource(R.string.bag_set_time))
                }
            },
            dismissButton = {
                TextButton(onClick = { isPickerOpen = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimePicker(state = pickerState)
                // Only an end time can be too early. The text always takes up its space and is
                // only made visible when needed, so the dialog doesn't move when it appears.
                if (after != null || !isValid) {
                    Text(
                        stringResource(R.string.bag_error_pickup_end),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(CLOCK_WIDTH)
                            .then(
                                // Invisible, and skipped by screen readers.
                                if (isValid) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun BagField(
    @StringRes label: Int,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    multiline: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}
