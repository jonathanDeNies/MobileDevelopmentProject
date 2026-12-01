package com.example.restredder.ui.orders

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.local.ReservationEntity
import com.example.restredder.data.model.Reservation
import com.example.restredder.data.repository.MyOrdersRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MyOrdersUiState(
    val isLoading: Boolean = true,
    // True until Firestore answers from the server; the list then comes from Room only.
    val isOffline: Boolean = false,
    val active: List<ReservationEntity> = emptyList(),
    val past: List<ReservationEntity> = emptyList()
) {
    val isEmpty: Boolean get() = active.isEmpty() && past.isEmpty()
}

class MyOrdersViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MyOrdersRepository(application)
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
                // Re-sorts when an active reservation's pickup time ends.
                while (true) {
                    val now = System.currentTimeMillis()
                    val (active, past) = orders.partition { it.isActiveAt(now) }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            active = active.sortedBy { order -> order.pickupStartMillis },
                            past = past
                        )
                    }
                    val nextEnd = active.mapNotNull { it.pickupEndMillis }.minOrNull() ?: break
                    delay((nextEnd - System.currentTimeMillis()).coerceAtLeast(1L))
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

    private fun ReservationEntity.isActiveAt(nowMillis: Long): Boolean {
        val end = pickupEndMillis ?: return false
        return status == Reservation.STATUS_RESERVED && end > nowMillis
    }

    private companion object {
        const val OFFLINE_DELAY_MILLIS = 1_500L
    }
}
