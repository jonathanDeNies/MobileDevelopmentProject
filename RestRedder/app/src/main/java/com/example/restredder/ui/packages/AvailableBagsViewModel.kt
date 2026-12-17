package com.example.restredder.ui.packages

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.location.DeviceLocationProvider
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.model.StoreCategory
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.GeocodingRepository
import com.example.restredder.data.repository.StoreRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint as OsmGeoPoint

// city is the store's municipality ("" when unknown); category is null when the store was deleted.
data class NearbyBag(
    val bag: Bag,
    val city: String,
    val category: StoreCategory?,
    val distanceKm: Double,
    val pickupEndMillis: Long
)

data class AvailableBagsUiState(
    val hasLocation: Boolean = false,
    // True when the location is a spot chosen on the map instead of a device fix.
    val isLocationPicked: Boolean = false,
    val isFindingLocation: Boolean = false,
    val locationUnavailable: Boolean = false,
    // Municipality of the customer's location; "" while looking it up or when unknown.
    val municipality: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    // Where distances are measured from; null until the location is known.
    val origin: PlaceResult? = null,
    // Every available bag, before filtering.
    val allBags: List<NearbyBag> = emptyList(),
    val filters: BagFilters = BagFilters(),
    // Choices in the filter sheet that aren't applied yet; null when the sheet is closed.
    val draft: BagFilters? = null
) {
    /** The bags to show: everything that passes the filters. */
    val bags: List<NearbyBag> get() = allBags.filter(filters::matches)

    /** How many bags the filter sheet would show. */
    val draftMatchCount: Int get() = draft?.let { allBags.count(it::matches) } ?: 0

    /** One pin per store with bags, for the map in the filter sheet. */
    val draftPins: List<FilterPin>
        get() {
            val filters = draft ?: return emptyList()
            return allBags.groupBy { it.bag.storeId }.mapNotNull { (storeId, storeBags) ->
                val location = storeBags.first().bag.location ?: return@mapNotNull null
                FilterPin(
                    storeId, location.latitude, location.longitude,
                    matches = storeBags.any(filters::matches)
                )
            }
        }
}

class AvailableBagsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BagRepository()
    private val storeRepository = StoreRepository()
    private val geocodingRepository = GeocodingRepository(application)
    private val locationProvider = DeviceLocationProvider(application)
    private val origin = MutableStateFlow<PlaceResult?>(null)
    private val _uiState = MutableStateFlow(AvailableBagsUiState())
    val uiState = _uiState.asStateFlow()
    private var locationJob: Job? = null
    private var bagsJob: Job? = null
    private var municipalityJob: Job? = null

    /** The customer's current location, passed on to the bag detail screen. */
    val currentOrigin: PlaceResult? get() = origin.value

    init {
        loadBags()
    }

    fun loadBags() {
        bagsJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        bagsJob = viewModelScope.launch {
            try {
                combine(
                    repository.observeActiveBags(),
                    storeRepository.observeAllStores(),
                    origin
                ) { bags, stores, place -> Triple(bags, stores.associateBy { it.id }, place) }
                    .collectLatest { (bags, stores, place) ->
                        val nearby = if (place == null) emptyList() else bags.mapNotNull { bag ->
                            val point = bag.location ?: return@mapNotNull null
                            val pickupEnd = bag.pickupEnd ?: return@mapNotNull null
                            if (!bag.active || bag.quantityLeft <= 0) {
                                return@mapNotNull null
                            }
                            val meters = OsmGeoPoint(place.latitude, place.longitude)
                                .distanceToAsDouble(OsmGeoPoint(point.latitude, point.longitude))
                            val store = stores[bag.storeId]
                            NearbyBag(
                                bag = bag,
                                city = store?.city.orEmpty(),
                                category = store?.let { StoreCategory.fromKey(it.category) },
                                distanceKm = meters / 1000.0,
                                pickupEndMillis = pickupEnd.toDate().time
                            )
                        }.sortedWith(compareBy({ it.distanceKm }, { it.bag.title }, { it.bag.id }))

                        while (true) {
                            val now = System.currentTimeMillis()
                            val available = nearby.filter { it.pickupEndMillis > now }
                            _uiState.update { it.copy(isLoading = false, allBags = available) }
                            val nextExpiry = available.minOfOrNull { it.pickupEndMillis }
                                ?: break
                            delay((nextExpiry - System.currentTimeMillis()).coerceAtLeast(1L))
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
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
            if (location != null) {
                updateLocation(PlaceResult(location.latitude, location.longitude, ""), picked = false)
            } else {
                _uiState.update { it.copy(isFindingLocation = false, locationUnavailable = true) }
            }
        }
    }

    /** Called when location permission is granted: leaves a chosen spot or a running lookup alone. */
    fun loadDeviceLocationIfMissing() {
        val state = _uiState.value
        if (!state.hasLocation && !state.isFindingLocation) useDeviceLocation()
    }

    fun useSelectedLocation(latitude: Double, longitude: Double) {
        locationJob?.cancel()
        updateLocation(PlaceResult(latitude, longitude, ""), picked = true)
    }

    fun openFilters() {
        _uiState.update { it.copy(draft = it.filters) }
    }

    fun changeDraft(draft: BagFilters) {
        _uiState.update { it.copy(draft = draft) }
    }

    fun applyDraft() {
        _uiState.update { it.copy(filters = it.draft ?: it.filters, draft = null) }
    }

    /** Closes the filter sheet without using the choices. */
    fun closeFilters() {
        _uiState.update { it.copy(draft = null) }
    }

    fun clearFilters() {
        _uiState.update { it.copy(filters = BagFilters()) }
    }

    private fun updateLocation(place: PlaceResult, picked: Boolean) {
        origin.value = place
        _uiState.update {
            it.copy(
                hasLocation = true, isLocationPicked = picked,
                isFindingLocation = false, locationUnavailable = false,
                municipality = "", origin = place
            )
        }
        findMunicipality(place)
    }

    // Runs next to loading the bags: the list doesn't wait for the name.
    private fun findMunicipality(place: PlaceResult) {
        // Only the latest location matters.
        municipalityJob?.cancel()
        municipalityJob = viewModelScope.launch {
            val name = geocodingRepository.municipality(place.latitude, place.longitude)
                .getOrDefault("")
            _uiState.update { it.copy(municipality = name) }
        }
    }
}
