package com.example.restredder.ui.map

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.location.DeviceLocationProvider
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.model.Store
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.FavoritesRepository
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

/** One marker on the map: a store that still has bags available. */
data class StoreMarker(
    val storeId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val city: String,
    // Total number of bags that can still be reserved in this store.
    val bagsLeft: Int
)

/** Where the map is looking; kept in the ViewModel so it survives a rotation. */
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double)

data class CustomerMapUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val stores: List<StoreMarker> = emptyList(),
    val selectedStoreId: String? = null,
    // Null until a device fix or a picked spot is known.
    val myLocation: PlaceResult? = null,
    // True when myLocation is a spot chosen on the map instead of a device fix.
    val isLocationPicked: Boolean = false,
    val isFindingLocation: Boolean = false,
    val locationUnavailable: Boolean = false,
    val favoriteIds: Set<String> = emptySet()
) {
    // Null when nothing is selected or the store no longer has bags.
    val selectedStore: StoreMarker? get() = stores.firstOrNull { it.storeId == selectedStoreId }
}

class CustomerMapViewModel(application: Application) : AndroidViewModel(application) {
    private val bagRepository = BagRepository()
    private val storeRepository = StoreRepository()
    private val locationProvider = DeviceLocationProvider(application)
    private val favoritesRepository = FavoritesRepository(application)
    private val customerId = favoritesRepository.currentCustomerId()

    private val _uiState = MutableStateFlow(CustomerMapUiState())
    val uiState = _uiState.asStateFlow()

    /** Last camera position; not part of the UI state, because moving the map shouldn't recompose. */
    var camera: MapCamera? = null
        private set

    private var storesJob: Job? = null
    private var locationJob: Job? = null

    init {
        loadStores()
        // Separate from the stores job, so Retry does not stop it.
        if (customerId != null) {
            viewModelScope.launch {
                favoritesRepository.observeFavoriteIds(customerId).collect { ids ->
                    _uiState.update { it.copy(favoriteIds = ids) }
                }
            }
        }
    }

    fun toggleFavorite(marker: StoreMarker) {
        val customerId = customerId ?: return
        viewModelScope.launch {
            if (marker.storeId in _uiState.value.favoriteIds) {
                favoritesRepository.remove(customerId, marker.storeId)
            } else {
                favoritesRepository.add(customerId, marker.storeId, marker.name, marker.address, marker.city)
            }
        }
    }

    fun loadStores() {
        storesJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        storesJob = viewModelScope.launch {
            try {
                // Realtime: a store disappears as soon as its last bag is reserved.
                combine(
                    bagRepository.observeActiveBags(),
                    storeRepository.observeAllStores()
                ) { bags, stores -> bags to stores.associateBy { it.id } }
                    .collectLatest { (bags, stores) ->
                        showAvailableBags(bags) { available ->
                            val markers = toMarkers(available, stores)
                            _uiState.update { it.copy(isLoading = false, stores = markers) }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun toMarkers(bags: List<Bag>, stores: Map<String, Store>): List<StoreMarker> =
        bags.groupBy { it.storeId }.mapNotNull { (storeId, storeBags) ->
            // Skip bags whose store was deleted.
            val store = stores[storeId] ?: return@mapNotNull null
            StoreMarker(
                storeId = storeId,
                name = store.name,
                latitude = store.latitude,
                longitude = store.longitude,
                address = store.address,
                city = store.city,
                bagsLeft = storeBags.sumOf { it.quantityLeft }
            )
        }

    fun useDeviceLocation() {
        if (locationJob?.isActive == true) return
        _uiState.update { it.copy(isFindingLocation = true, locationUnavailable = false) }
        locationJob = viewModelScope.launch {
            val location = try {
                locationProvider.currentLocation()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                null
            }
            _uiState.update {
                it.copy(
                    myLocation = location?.let { l -> PlaceResult(l.latitude, l.longitude, "") }
                        ?: it.myLocation,
                    // A failed lookup keeps the spot that was chosen.
                    isLocationPicked = location == null && it.isLocationPicked,
                    isFindingLocation = false,
                    locationUnavailable = location == null
                )
            }
        }
    }

    fun useSelectedLocation(latitude: Double, longitude: Double) {
        locationJob?.cancel()
        // A cancelled lookup never resets these itself.
        _uiState.update {
            it.copy(
                myLocation = PlaceResult(latitude, longitude, ""),
                isLocationPicked = true,
                isFindingLocation = false,
                locationUnavailable = false
            )
        }
    }

    /** Called when location permission is granted: leaves a known location or a running lookup alone. */
    fun loadDeviceLocationIfMissing() {
        val state = _uiState.value
        if (state.myLocation == null && !state.isFindingLocation) useDeviceLocation()
    }

    fun onStoreClick(storeId: String) {
        _uiState.update { it.copy(selectedStoreId = storeId) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedStoreId = null) }
    }

    fun onCameraMoved(newCamera: MapCamera) {
        camera = newCamera
    }
}
