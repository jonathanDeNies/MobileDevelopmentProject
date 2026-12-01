package com.example.restredder.ui.packages

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.StoreRepository
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.util.GeoPoint as OsmGeoPoint

// distanceKm is only used for sorting; city is the store's municipality ("" when unknown).
data class NearbyBag(val bag: Bag, val city: String, val distanceKm: Double, val pickupEndMillis: Long)

data class AvailableBagsUiState(
    val hasLocation: Boolean = false,
    val isFindingLocation: Boolean = false,
    val locationUnavailable: Boolean = false,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val bags: List<NearbyBag> = emptyList()
)

class AvailableBagsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BagRepository()
    private val storeRepository = StoreRepository()
    private val origin = MutableStateFlow<PlaceResult?>(null)
    private val _uiState = MutableStateFlow(AvailableBagsUiState())
    val uiState = _uiState.asStateFlow()
    private var locationJob: Job? = null
    private var bagsJob: Job? = null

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
                            val city = stores[bag.storeId]?.city.orEmpty()
                            NearbyBag(bag, city, meters / 1000.0, pickupEnd.toDate().time)
                        }.sortedWith(compareBy({ it.distanceKm }, { it.bag.title }, { it.bag.id }))

                        while (true) {
                            val now = System.currentTimeMillis()
                            val available = nearby.filter { it.pickupEndMillis > now }
                            _uiState.update { it.copy(isLoading = false, bags = available) }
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
                currentLocation()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                null
            }
            if (location != null) {
                updateLocation(PlaceResult(location.latitude, location.longitude, ""))
            } else {
                _uiState.update { it.copy(isFindingLocation = false, locationUnavailable = true) }
            }
        }
    }

    fun useSelectedLocation(latitude: Double, longitude: Double) {
        locationJob?.cancel()
        updateLocation(PlaceResult(latitude, longitude, ""))
    }

    private fun updateLocation(place: PlaceResult) {
        origin.value = place
        _uiState.update { it.copy(hasLocation = true, isFindingLocation = false, locationUnavailable = false) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location? {
        val context = getApplication<Application>()
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { (fine || it != LocationManager.GPS_PROVIDER) && manager.isProviderEnabled(it) }
        for (provider in providers) {
            val location = withTimeoutOrNull(8_000L) {
                suspendCancellableCoroutine<Location?> { continuation ->
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(
                        manager, provider, signal, ContextCompat.getMainExecutor(context)
                    ) { result -> continuation.resume(result) }
                }
            }
            if (location != null) return location
        }
        return null
    }
}
