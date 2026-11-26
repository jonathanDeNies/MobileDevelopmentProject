package com.example.restredder.ui.packages

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.repository.BagOffer
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.StoreUnavailableException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BagForm(
    val title: String = "",
    val description: String = "",
    val price: String = "",
    val originalValue: String = "",
    val quantity: String = "",
    val pickupStart: Int? = null,
    val pickupEnd: Int? = null
)

data class CreateBagUiState(
    val isPublishing: Boolean = false,
    val isPublished: Boolean = false,
    @get:StringRes val errorRes: Int? = null
)

class CreateBagViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val storeId: String = checkNotNull(savedStateHandle[STORE_ID])
    private val repository = BagRepository()
    private val _uiState = MutableStateFlow(CreateBagUiState())
    val uiState = _uiState.asStateFlow()

    fun publish(form: BagForm) {
        if (_uiState.value.isPublishing || _uiState.value.isPublished) return

        val price = parsePrice(form.price)
        val originalValue = parsePrice(form.originalValue)
        val quantity = form.quantity.trim().toIntOrNull()
        val today = Calendar.getInstance()
        val start = pickupTimeToday(form.pickupStart, today)
        val end = pickupTimeToday(form.pickupEnd, today)

        val error = when {
            form.title.isBlank() || form.description.isBlank() -> R.string.bag_error_required
            price == null || originalValue == null || price > originalValue -> R.string.bag_error_price
            quantity == null || quantity <= 0 -> R.string.bag_error_quantity
            start == null || end == null || !end.after(start) || !end.after(today.time) ->
                R.string.bag_error_pickup
            else -> null
        }
        if (error != null) {
            _uiState.value = CreateBagUiState(errorRes = error)
            return
        }

        val offer = BagOffer(
            title = form.title.trim(),
            description = form.description.trim(),
            price = checkNotNull(price),
            originalValue = checkNotNull(originalValue),
            quantity = checkNotNull(quantity),
            pickupStart = Timestamp(checkNotNull(start)),
            pickupEnd = Timestamp(checkNotNull(end))
        )

        _uiState.value = CreateBagUiState(isPublishing = true)
        viewModelScope.launch {
            try {
                repository.publish(storeId, offer)
                _uiState.value = CreateBagUiState(isPublished = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorRes = when {
                    e is StoreUnavailableException -> R.string.bag_error_store
                    e is FirebaseFirestoreException -> when (e.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            R.string.bag_error_permission
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            R.string.error_network
                        else -> R.string.bag_error_publish
                    }
                    else -> R.string.bag_error_publish
                }
                _uiState.value = CreateBagUiState(errorRes = errorRes)
            }
        }
    }

    private fun parsePrice(input: String): Double? {
        val value = input.trim()
        if (!PRICE_PATTERN.matches(value)) return null
        return value.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    }

    companion object {
        const val STORE_ID = "storeId"
        private val PRICE_PATTERN = Regex("[0-9]+([.,][0-9]{1,2})?")
    }
}

internal const val MINUTES_PER_HOUR = 60

internal fun pickupTimeToday(minutes: Int?, today: Calendar): Date? {
    if (minutes == null || minutes !in 0 until 24 * MINUTES_PER_HOUR) return null
    return try {
        val time = (today.clone() as Calendar).apply {
            isLenient = false
            set(Calendar.HOUR_OF_DAY, minutes / MINUTES_PER_HOUR)
            set(Calendar.MINUTE, minutes % MINUTES_PER_HOUR)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        time.time
    } catch (_: IllegalArgumentException) {
        null
    }
}
