package com.example.restredder.ui.orders

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.local.ReservationEntity
import com.example.restredder.data.model.Reservation
import com.example.restredder.data.repository.MyOrdersRepository
import com.example.restredder.data.repository.NotSignedInException
import com.example.restredder.data.repository.PickupStartedException
import com.example.restredder.data.repository.ReservationNotCancellableException
import com.example.restredder.data.repository.ReservationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One order in the list; [canCancel] is true until the pickup window starts. */
data class OrderItem(val order: ReservationEntity, val canCancel: Boolean)

data class MyOrdersUiState(
    val isLoading: Boolean = true,
    // True until Firestore answers from the server; the list then comes from Room only.
    val isOffline: Boolean = false,
    val active: List<OrderItem> = emptyList(),
    // Picked up, or the pickup window ended without pickup.
    val past: List<OrderItem> = emptyList(),
    val cancelled: List<OrderItem> = emptyList(),
    // Everything that isn't active, newest first: past and cancelled together.
    val earlier: List<OrderItem> = emptyList(),
    // The order the customer is asked to confirm cancelling.
    val confirmCancel: ReservationEntity? = null,
    val cancellingId: String? = null,
    // One-time snackbar message, cleared once shown.
    @StringRes val messageRes: Int? = null
) {
    val isEmpty: Boolean get() = active.isEmpty() && earlier.isEmpty()
}

class MyOrdersViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MyOrdersRepository(application)
    private val reservationRepository = ReservationRepository()
    private val _uiState = MutableStateFlow(MyOrdersUiState())
    val uiState = _uiState.asStateFlow()
    private var syncJob: Job? = null

    init {
        val customerId = repository.currentCustomerId()
        if (customerId == null) {
            _uiState.update { it.copy(isLoading = false) }
        } else {
            observe(customerId)
            sync(customerId)
        }
    }

    private fun observe(customerId: String) {
        viewModelScope.launch {
            repository.observeOrders(customerId).collectLatest { orders ->
                // Updates again when a pickup window starts (no more cancelling) or ends (to Past).
                while (true) {
                    val now = System.currentTimeMillis()
                    val (active, earlier) = orders.partition { it.isActiveAt(now) }
                    // Room already returns the newest first.
                    val earlierItems = earlier.map { order -> OrderItem(order, canCancel = false) }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            active = active.sortedBy { order -> order.pickupStartMillis }
                                .map { order -> OrderItem(order, order.canCancelAt(now)) },
                            past = earlierItems.filter { item -> !item.order.isCancelled },
                            cancelled = earlierItems.filter { item -> item.order.isCancelled },
                            earlier = earlierItems
                        )
                    }
                    val nextChange = active
                        .flatMap { listOfNotNull(it.pickupStartMillis, it.pickupEndMillis) }
                        .filter { it > now }
                        .minOrNull() ?: break
                    delay((nextChange - System.currentTimeMillis()).coerceAtLeast(1L))
                }
            }
        }
    }

    private fun sync(customerId: String) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                repository.sync(customerId).collectLatest { fromServer ->
                    // Firestore answers from its cache first, even online: wait a moment
                    // for the server so the offline banner doesn't flash on every visit.
                    if (!fromServer) delay(OFFLINE_DELAY_MILLIS)
                    _uiState.update { it.copy(isOffline = !fromServer) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Room still has the saved orders; show them as offline.
                _uiState.update { it.copy(isOffline = true) }
            }
        }
    }

    fun askCancel(order: ReservationEntity) {
        if (_uiState.value.cancellingId != null) return
        if (_uiState.value.isOffline) {
            _uiState.update { it.copy(messageRes = R.string.cancel_error_offline) }
            return
        }
        _uiState.update { it.copy(confirmCancel = order) }
    }

    fun dismissCancel() {
        _uiState.update { it.copy(confirmCancel = null) }
    }

    fun confirmCancel() {
        val order = _uiState.value.confirmCancel ?: return
        _uiState.update { it.copy(confirmCancel = null, cancellingId = order.id) }
        viewModelScope.launch {
            val message = try {
                reservationRepository.cancel(order.id)
                // The Firestore listener moves the order to Past via Room.
                R.string.cancel_success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cancelErrorRes(e)
            }
            _uiState.update { it.copy(cancellingId = null, messageRes = message) }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(messageRes = null) }
    }

    @StringRes
    private fun cancelErrorRes(e: Exception): Int {
        // Exceptions thrown inside a transaction may arrive wrapped.
        val cause = if (e is FirebaseFirestoreException && e.cause != null) e.cause else e
        return when {
            cause is PickupStartedException -> R.string.cancel_error_started
            cause is ReservationNotCancellableException -> R.string.cancel_error_not_possible
            cause is NotSignedInException -> R.string.reserve_error_signed_out
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                R.string.cancel_error_offline
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                R.string.cancel_error_permission
            else -> R.string.cancel_error_generic
        }
    }

    private fun ReservationEntity.isActiveAt(nowMillis: Long): Boolean {
        val end = pickupEndMillis ?: return false
        return status == Reservation.STATUS_RESERVED && end > nowMillis
    }

    private val ReservationEntity.isCancelled: Boolean
        get() = status == Reservation.STATUS_CANCELLED

    private fun ReservationEntity.canCancelAt(nowMillis: Long): Boolean {
        val start = pickupStartMillis ?: return false
        return status == Reservation.STATUS_RESERVED && start > nowMillis
    }

    private companion object {
        const val OFFLINE_DELAY_MILLIS = 1_500L
    }
}
