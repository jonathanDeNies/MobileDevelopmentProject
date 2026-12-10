package com.example.restredder.data.repository

import android.content.Context
import android.os.SystemClock
import com.example.restredder.data.local.AppDatabase
import com.example.restredder.data.local.CachedAddress
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.data.remote.NominatimApi
import com.example.restredder.data.remote.NominatimClient
import com.example.restredder.data.remote.NominatimPlace
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class GeocodingRepository(
    context: Context,
    private val api: NominatimApi = NominatimClient.api
) {
    private val cache = AppDatabase.get(context).cachedAddressDao()

    suspend fun search(query: String): Result<List<PlaceResult>> = request {
        throttled { api.search(query = query.trim(), language = language()) }
            .mapNotNull { it.toPlaceResult() }
    }

    /** Full address of a spot (street and house number). */
    suspend fun reverse(latitude: Double, longitude: Double): Result<PlaceResult> =
        reverse(latitude, longitude, ZOOM_ADDRESS)

    /** Name of the municipality a spot is in; "" when there is none (e.g. at sea). */
    suspend fun municipality(latitude: Double, longitude: Double): Result<String> =
        reverse(latitude, longitude, ZOOM_MUNICIPALITY).map { it.city }

    private suspend fun reverse(
        latitude: Double,
        longitude: Double,
        zoom: Int
    ): Result<PlaceResult> = request {
        val language = language()
        val key = cacheKey(latitude, longitude, zoom, language)
        val cached = cache.find(key)
        if (cached != null) {
            PlaceResult(latitude, longitude, cached.displayName, cached.city)
        } else {
            val place = throttled { api.reverse(latitude, longitude, language, zoom) }
            val address = place.displayName.orEmpty()
            val city = place.address?.municipalityName().orEmpty()
            // Nothing found: don't remember that, a later request may succeed.
            if (address.isNotBlank()) {
                cache.insert(CachedAddress(key, address, city, System.currentTimeMillis()))
            }
            PlaceResult(latitude, longitude, address, city)
        }
    }

    // 4 decimals is about 10 m. Locale.US: always a dot, whatever the phone's language.
    private fun cacheKey(latitude: Double, longitude: Double, zoom: Int, language: String): String =
        String.format(Locale.US, "%.4f,%.4f,%d,%s", latitude, longitude, zoom, language)

    private suspend fun <T> request(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun language(): String = Locale.getDefault().language

    private fun NominatimPlace.toPlaceResult(): PlaceResult? {
        val latitude = lat?.toDoubleOrNull() ?: return null
        val longitude = lon?.toDoubleOrNull() ?: return null
        return PlaceResult(
            latitude, longitude, displayName.orEmpty(), address?.municipalityName().orEmpty()
        )
    }

    companion object {
        // How detailed Nominatim's answer is.
        private const val ZOOM_ADDRESS = 18
        private const val ZOOM_MUNICIPALITY = 10

        // Nominatim usage policy: at most 1 request per second (shared by the whole app).
        private const val MIN_INTERVAL_MS = 1_000L
        private val mutex = Mutex()
        private var lastRequestAt = 0L

        private suspend fun <T> throttled(block: suspend () -> T): T = mutex.withLock {
            val wait = lastRequestAt + MIN_INTERVAL_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            try {
                block()
            } finally {
                lastRequestAt = SystemClock.elapsedRealtime()
            }
        }
    }
}
