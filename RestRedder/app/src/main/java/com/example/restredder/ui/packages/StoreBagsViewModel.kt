package com.example.restredder.ui.packages

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Reservation
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.ReservationRepository
import com.example.restredder.ui.packages.CreateBagViewModel.Companion.STORE_ID
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BagAction(
    @get:StringRes val label: Int,
    @get:StringRes val title: Int,
    @get:StringRes val message: Int,
    @get:StringRes val error: Int
) {
    TAKE_OFFLINE(
        R.string.bag_take_offline,
        R.string.bag_take_offline_title,
        R.string.bag_take_offline_message,
        R.string.bag_error_remove
    ),
    PUT_ONLINE(
        R.string.bag_put_online,
        R.string.bag_put_online_title,
        R.string.bag_put_online_message,
        R.string.bag_error_put_online
    ),
    DELETE(
        R.string.bag_delete,
        R.string.bag_delete_title,
        R.string.bag_delete_message,
        R.string.bag_error_delete
    )
}

data class PendingBagAction(val bag: Bag, val action: BagAction)

/** Reservations for one bag: one reservation can be for several bags. Cancelled ones don't count. */
data class ReservationCount(val reservations: Int = 0, val bags: Int = 0)

data class StoreBagsUiState(
    val storeName: String? = null,
    val bags: List<Bag> = emptyList(),
    // Per bag id; bags without reservations aren't in it. Null until loaded.
    val reservationCounts: Map<String, ReservationCount>? = null,
    val reservationsFailed: Boolean = false,
    val isLoading: Boolean = true,
    val pendingAction: PendingBagAction? = null,
    val isUpdating: Boolean = false,
    @get:StringRes val errorRes: Int? = null,
    @get:StringRes val actionErrorRes: Int? = null
)

class StoreBagsViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val storeId: String = checkNotNull(savedStateHandle[STORE_ID])
    private val repository = BagRepository()
    private val reservationRepository = ReservationRepository()
    private val _uiState = MutableStateFlow(StoreBagsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val store = repository.getOwnedStore(storeId)
                _uiState.update { it.copy(storeName = store.name) }
                repository.observeStoreBags(storeId).collect { bags ->
                    _uiState.update { it.copy(bags = bags, isLoading = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = R.string.bag_error_list) }
            }
        }
        observeReservations()
    }

    // Separate from the bags: when this fails, the merchant can still manage their bags.
    private fun observeReservations() {
        viewModelScope.launch {
            try {
                reservationRepository.observeStoreReservations(storeId).collect { reservations ->
                    _uiState.update { it.copy(reservationCounts = countPerBag(reservations)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No longer live, so don't keep showing an old number.
                _uiState.update { it.copy(reservationCounts = null, reservationsFailed = true) }
            }
        }
    }

    private fun countPerBag(reservations: List<Reservation>): Map<String, ReservationCount> =
        reservations
            .filter { it.status != Reservation.STATUS_CANCELLED }
            .groupBy { it.bagId }
            .mapValues { (_, forBag) -> ReservationCount(forBag.size, forBag.sumOf { it.quantity }) }

    fun requestAction(bag: Bag, action: BagAction) {
        _uiState.update { it.copy(pendingAction = PendingBagAction(bag, action), actionErrorRes = null) }
    }

    fun dismissAction() {
        if (!_uiState.value.isUpdating) {
            _uiState.update { it.copy(pendingAction = null, actionErrorRes = null) }
        }
    }

    fun confirmAction() {
        val state = _uiState.value
        val pending = state.pendingAction ?: return
        if (state.isUpdating) return
        _uiState.update { it.copy(isUpdating = true, actionErrorRes = null) }
        viewModelScope.launch {
            try {
                when (pending.action) {
                    BagAction.TAKE_OFFLINE -> repository.setActive(storeId, pending.bag.id, false)
                    BagAction.PUT_ONLINE -> repository.setActive(storeId, pending.bag.id, true)
                    BagAction.DELETE -> repository.delete(storeId, pending.bag.id)
                }
                _uiState.update { it.copy(isUpdating = false, pendingAction = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is FirebaseFirestoreException &&
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                ) R.string.bag_error_manage_permission else pending.action.error
                _uiState.update { it.copy(isUpdating = false, actionErrorRes = error) }
            }
        }
    }
}
