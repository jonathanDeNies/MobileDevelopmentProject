package com.example.restredder.ui.packages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Store
import com.example.restredder.data.repository.BagRepository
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
    val distanceKm: Double? = null
) {
    // The store's current position; falls back to the copy on the bag.
    val storeLatitude: Double? get() = store?.latitude ?: bag?.location?.latitude
    val storeLongitude: Double? get() = store?.longitude ?: bag?.location?.longitude
}

class BagDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val bagRepository = BagRepository()
    private val storeRepository = StoreRepository()

    private val bagId: String = checkNotNull(savedStateHandle[ARG_BAG_ID])
    private val originLatitude = savedStateHandle.get<String>(ARG_ORIGIN_LAT)?.toDoubleOrNull()
    private val originLongitude = savedStateHandle.get<String>(ARG_ORIGIN_LON)?.toDoubleOrNull()

    private val _uiState = MutableStateFlow(BagDetailUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load()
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
        val available = bag != null && bag.active && bag.quantityLeft > 0 &&
            (bag.pickupEnd?.toDate()?.time ?: 0L) > now

        _uiState.update {
            val state = it.copy(isLoading = false, isUnavailable = !available, bag = bag, store = store)
            state.copy(distanceKm = distanceKm(state.storeLatitude, state.storeLongitude))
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
