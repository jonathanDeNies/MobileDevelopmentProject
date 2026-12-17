package com.example.restredder.ui.orders

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.model.PickupCode
import com.example.restredder.data.model.Reservation
import com.example.restredder.data.repository.PickupCodeNotFoundException
import com.example.restredder.data.repository.ReservationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PickupUiState(
    // The reservation that belongs to the checked code; null until a code is found.
    val reservation: Reservation? = null,
    // Set when the merchant checks the code before or after the pickup window.
    @get:StringRes val warningRes: Int? = null,
    val isCollected: Boolean = false,
    val isBusy: Boolean = false,
    @get:StringRes val errorRes: Int? = null
)

/** Pickup in the store (H6): check the customer's code, then mark the reservation as collected. */
class PickupViewModel : ViewModel() {
    private val repository = ReservationRepository()
    private val _uiState = MutableStateFlow(PickupUiState())
    val uiState = _uiState.asStateFlow()

    // Exactly what was typed: changing the text while typing makes the keyboard lose letters.
    // Compose state, so the text field gets it back right away.
    var typedCode by mutableStateOf("")
        private set

    /** The typed text as a pickup code, without spaces and in capitals. */
    val code: String get() = PickupCode.normalize(typedCode)

    val isCodeComplete: Boolean get() = PickupCode.isValid(code)

    fun onCodeChange(input: String) {
        typedCode = input
        _uiState.update { it.copy(errorRes = null) }
    }

    fun checkCode() {
        if (!isCodeComplete || _uiState.value.isBusy) return
        runAction {
            val reservation = repository.findByPickupCode(code)
            _uiState.update {
                it.copy(reservation = reservation, warningRes = pickupWarning(reservation))
            }
        }
    }

    fun confirmPickup() {
        val state = _uiState.value
        val reservation = state.reservation ?: return
        if (state.isBusy || state.isCollected) return
        runAction {
            repository.markCollected(reservation.id, code)
            _uiState.update { it.copy(isCollected = true, warningRes = null) }
        }
    }

    /** Back to an empty code field, for the next customer or a wrong code. */
    fun reset() {
        if (_uiState.value.isBusy) return
        typedCode = ""
        _uiState.value = PickupUiState()
    }

    private fun runAction(action: suspend () -> Unit) {
        _uiState.update { it.copy(isBusy = true, errorRes = null) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isBusy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pickup failed", e)
                _uiState.update { it.copy(isBusy = false, errorRes = errorRes(e)) }
            }
        }
    }

    // Only a warning: the merchant decides whether to hand over a bag early or late.
    @StringRes
    private fun pickupWarning(reservation: Reservation): Int? {
        val now = System.currentTimeMillis()
        val start = reservation.pickupStart?.toDate()?.time
        val end = reservation.pickupEnd?.toDate()?.time
        return when {
            start != null && now < start -> R.string.pickup_warning_early
            end != null && now > end -> R.string.pickup_warning_late
            else -> null
        }
    }

    @StringRes
    private fun errorRes(e: Exception): Int {
        // Exceptions thrown inside a transaction may arrive wrapped.
        val cause = if (e is FirebaseFirestoreException && e.cause != null) e.cause else e
        return when {
            cause is PickupCodeNotFoundException -> R.string.pickup_error_not_found
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                R.string.error_network
            else -> R.string.pickup_error_generic
        }
    }
}

private const val TAG = "PickupViewModel"
