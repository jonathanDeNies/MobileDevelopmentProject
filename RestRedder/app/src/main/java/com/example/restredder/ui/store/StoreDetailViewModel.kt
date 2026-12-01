package com.example.restredder.ui.store

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.model.Store
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.StoreRepository
import com.example.restredder.ui.packages.showAvailableBags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint as OsmGeoPoint

data class StoreDetailUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    // The store was deleted.
    val isUnavailable: Boolean = false,
    val store: Store? = null,
    // Only bags the customer can still reserve.
    val bags: List<Bag> = emptyList(),
    // Null when the customer's location is unknown.
    val distanceKm: Double? = null
)

/** A store as the customer sees it: its info and its available bags (opened from the map). */
class StoreDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val bagRepository = BagRepository()
    private val storeRepository = StoreRepository()

    private val storeId: String = checkNotNull(savedStateHandle[ARG_STORE_ID])
    private val originLatitude = savedStateHandle.get<String>(ARG_ORIGIN_LAT)?.toDoubleOrNull()
    private val originLongitude = savedStateHandle.get<String>(ARG_ORIGIN_LON)?.toDoubleOrNull()

    private val _uiState = MutableStateFlow(StoreDetailUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null

    /** The customer's location, passed on to the bag detail screen. */
    val origin: PlaceResult?
        get() = if (originLatitude != null && originLongitude != null) {
            PlaceResult(originLatitude, originLongitude, "")
        } else {
            null
        }

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        loadJob = viewModelScope.launch {
            try {
                // Realtime: reserved or expired bags disappear immediately.
                combine(
                    storeRepository.observeStore(storeId),
                    bagRepository.observeActiveStoreBags(storeId)
                ) { store, bags -> store to bags }
                    .collectLatest { (store, bags) ->
                        showAvailableBags(bags) { available ->
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isUnavailable = store == null,
                                    store = store,
                                    bags = available,
                                    distanceKm = store?.let(::distanceKm)
                                )
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun distanceKm(store: Store): Double? {
        if (originLatitude == null || originLongitude == null) return null
        val meters = OsmGeoPoint(originLatitude, originLongitude)
            .distanceToAsDouble(OsmGeoPoint(store.latitude, store.longitude))
        return meters / 1000.0
    }

    companion object {
        const val ARG_STORE_ID = "storeId"
        const val ARG_ORIGIN_LAT = "originLat"
        const val ARG_ORIGIN_LON = "originLon"
    }
}
