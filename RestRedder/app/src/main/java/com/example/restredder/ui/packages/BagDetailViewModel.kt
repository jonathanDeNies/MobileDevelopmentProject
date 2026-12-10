package com.example.restredder.ui.packages

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Store
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.BagUnavailableException
import com.example.restredder.data.repository.FavoritesRepository
import com.example.restredder.data.repository.NotEnoughBagsException
import com.example.restredder.data.repository.NotSignedInException
import com.example.restredder.data.repository.ReservationRepository
import com.example.restredder.data.repository.StoreRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint as OsmGeoPoint

data class BagDetailUiState(
    val isLoading: Boolean = true,
    // Deleted, taken offline, sold out or pickup window over.
    val isUnavailable: Boolean = false,
    val loadFailed: Boolean = false,
    val bag: Bag? = null,
    val store: Store? = null,
    // Null when the customer's location is unknown.
    val distanceKm: Double? = null,
    val reserve: ReserveUiState = ReserveUiState(),
    // Still online and in its pickup window, but every bag is reserved.
    val isSoldOut: Boolean = false,
    // Set after a successful reservation: the popup with the pickup code.
    val reserved: ReservedInfo? = null,
    val favoriteStoreIds: Set<String> = emptySet()
) {
    val isStoreFavorite: Boolean get() = bag != null && bag.storeId in favoriteStoreIds

    // Waits until the pickup code popup is closed.
    val showSoldOutDialog: Boolean
        get() = isSoldOut && reserved == null && !reserve.isReserving
    val showReservedDialog: Boolean get() = reserved != null

    // The store's current position; falls back to the copy on the bag.
    val storeLatitude: Double? get() = store?.latitude ?: bag?.location?.latitude
    val storeLongitude: Double? get() = store?.longitude ?: bag?.location?.longitude
}

data class ReservedInfo(
    val quantity: Int,
    val pickupCode: String,
    // This customer took the last bags: OK goes back to the list instead of "sold out".
    val lastBags: Boolean
)

data class ReserveUiState(
    val isSheetOpen: Boolean = false,
    val quantity: Int = 1,
    val isReserving: Boolean = false,
    // True when someone else reserved and the chosen amount had to be lowered.
    val quantityLowered: Boolean = false,
    @StringRes val errorRes: Int? = null
)

class BagDetailViewModel(application: Application, savedStateHandle: SavedStateHandle) :
    AndroidViewModel(application) {
    private val bagRepository = BagRepository()
    private val storeRepository = StoreRepository()
    private val reservationRepository = ReservationRepository()
    private val favoritesRepository = FavoritesRepository(application)
    private val customerId = favoritesRepository.currentCustomerId()

    private val bagId: String = checkNotNull(savedStateHandle[ARG_BAG_ID])
    private val originLatitude = savedStateHandle.get<String>(ARG_ORIGIN_LAT)?.toDoubleOrNull()
    private val originLongitude = savedStateHandle.get<String>(ARG_ORIGIN_LON)?.toDoubleOrNull()

    private val _uiState = MutableStateFlow(BagDetailUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load()
        // Separate from the load job, so Retry does not stop it.
        if (customerId != null) {
            viewModelScope.launch {
                favoritesRepository.observeFavoriteIds(customerId).collect { ids ->
                    _uiState.update { it.copy(favoriteStoreIds = ids) }
                }
            }
        }
    }

    fun toggleStoreFavorite() {
        val customerId = customerId ?: return
        val state = _uiState.value
        val storeId = state.bag?.storeId ?: return
        viewModelScope.launch {
            if (state.isStoreFavorite) {
                favoritesRepository.remove(customerId, storeId)
            } else {
                val store = state.store ?: return@launch
                favoritesRepository.add(customerId, storeId, store.name, store.address, store.city)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun load() {
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        loadJob = viewModelScope.launch {
            try {
                // Realtime: the screen updates when the bag or its store changes.
                bagRepository.observeBag(bagId)
                    .flatMapLatest { bag ->
                        if (bag == null) flowOf(null to null)
                        else storeRepository.observeStore(bag.storeId).map { store -> bag to store }
                    }
                    .collect { (bag, store) -> show(bag, store) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                // Security rules refuse bags that were taken offline.
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    _uiState.update { it.copy(isLoading = false, isUnavailable = true) }
                } else {
                    _uiState.update { it.copy(isLoading = false, loadFailed = true) }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun show(bag: Bag?, store: Store?) {
        val now = System.currentTimeMillis()
        val online = bag != null && bag.active && (bag.pickupEnd?.toDate()?.time ?: 0L) > now
        val available = online && bag.quantityLeft > 0
        val soldOut = online && bag.quantityLeft <= 0

        _uiState.update {
            val state = it.copy(
                isLoading = false, isUnavailable = !available, isSoldOut = soldOut,
                bag = bag, store = store,
                reserve = it.reserve.followCount(if (available) bag?.quantityLeft ?: 0 else 0)
            )
            state.copy(distanceKm = distanceKm(state.storeLatitude, state.storeLongitude))
        }
    }

    // Keeps the chosen amount within the live count; closes the sheet when nothing is left.
    private fun ReserveUiState.followCount(quantityLeft: Int): ReserveUiState = when {
        !isSheetOpen || isReserving -> this
        quantityLeft <= 0 -> copy(isSheetOpen = false, quantity = 1, quantityLowered = false, errorRes = null)
        quantity > quantityLeft -> copy(quantity = quantityLeft, quantityLowered = true)
        else -> this
    }

    fun openReserveSheet() {
        if (_uiState.value.isUnavailable) return
        _uiState.update {
            it.copy(reserve = it.reserve.copy(isSheetOpen = true, quantity = 1, quantityLowered = false, errorRes = null))
        }
    }

    fun closeReserveSheet() {
        _uiState.update {
            if (it.reserve.isReserving) it else it.copy(reserve = it.reserve.copy(isSheetOpen = false))
        }
    }

    fun changeQuantity(delta: Int) {
        _uiState.update {
            val max = it.bag?.quantityLeft ?: 1
            val quantity = (it.reserve.quantity + delta).coerceIn(1, max.coerceAtLeast(1))
            it.copy(reserve = it.reserve.copy(quantity = quantity, quantityLowered = false, errorRes = null))
        }
    }

    fun reserve() {
        val reserve = _uiState.value.reserve
        if (reserve.isReserving || _uiState.value.isUnavailable) return
        _uiState.update { it.copy(reserve = reserve.copy(isReserving = true, errorRes = null)) }
        viewModelScope.launch {
            try {
                val result = reservationRepository.reserve(bagId, reserve.quantity)
                val info = ReservedInfo(reserve.quantity, result.pickupCode, lastBags = result.quantityLeft == 0)
                _uiState.update { it.copy(reserve = ReserveUiState(), reserved = info) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(reserve = it.reserve.copy(isReserving = false, errorRes = reserveErrorRes(e)))
                }
            }
        }
    }

    fun dismissReserved() {
        _uiState.update { it.copy(reserved = null) }
    }

    @StringRes
    private fun reserveErrorRes(e: Exception): Int {
        // Exceptions thrown inside a transaction may arrive wrapped.
        val cause = if (e is FirebaseFirestoreException && e.cause != null) e.cause else e
        return when {
            cause is NotEnoughBagsException -> R.string.reserve_error_not_enough
            cause is BagUnavailableException -> R.string.bag_detail_unavailable
            cause is NotSignedInException -> R.string.reserve_error_signed_out
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                R.string.reserve_error_permission
            else -> R.string.reserve_error_generic
        }
    }

    private fun distanceKm(latitude: Double?, longitude: Double?): Double? {
        if (latitude == null || longitude == null) return null
        if (originLatitude == null || originLongitude == null) return null
        val meters = OsmGeoPoint(originLatitude, originLongitude)
            .distanceToAsDouble(OsmGeoPoint(latitude, longitude))
        return meters / 1000.0
    }

    companion object {
        const val ARG_BAG_ID = "bagId"
        const val ARG_ORIGIN_LAT = "originLat"
        const val ARG_ORIGIN_LON = "originLon"
    }
}
