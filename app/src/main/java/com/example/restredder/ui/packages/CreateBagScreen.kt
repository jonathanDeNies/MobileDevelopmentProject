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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateBagScreen(onBack: () -> Unit, viewModel: CreateBagViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var originalValue by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var pickupStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickupEnd by rememberSaveable { mutableStateOf<Int?>(null) }

    BackHandler(enabled = state.isPublishing) {}
    LaunchedEffect(state.isPublished) {
        if (state.isPublished) {
            Toast.makeText(context, R.string.bag_published, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.publish_bag_title)) },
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
            val enabled = !state.isPublishing
            BagField(R.string.bag_title, title, { title = it }, enabled)
            BagField(R.string.bag_description, description, { description = it }, enabled, multiline = true)
            BagField(R.string.bag_price, price, { price = it }, enabled, KeyboardType.Decimal)
            BagField(
                R.string.bag_original_value, originalValue, { originalValue = it }, enabled,
                KeyboardType.Decimal
            )
            BagField(R.string.bag_quantity, quantity, { quantity = it }, enabled, KeyboardType.Number)
            Text(stringResource(R.string.bag_pickup_hint), style = MaterialTheme.typography.bodyMedium)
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
                enabled = enabled && pickupStart != null && pickupEnd != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.publish_bag_title))
            }
        }
    }
}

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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimePicker(state = pickerState)
                if (!isValid) {
                    Text(
                        stringResource(R.string.bag_error_pickup),
                        color = MaterialTheme.colorScheme.error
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
