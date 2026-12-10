package com.example.restredder.ui.packages

import com.example.restredder.data.model.StoreCategory

/** What the customer filters on. Empty categories means every category. */
data class BagFilters(
    val maxDistanceKm: Int = MAX_DISTANCE_KM,
    val categories: Set<StoreCategory> = emptySet()
) {
    /** The far end of the slider means "any distance", so no bags are hidden by default. */
    val hasDistanceLimit: Boolean get() = maxDistanceKm < MAX_DISTANCE_KM

    /** Number shown on the filter icon. */
    val activeCount: Int get() = (if (hasDistanceLimit) 1 else 0) + categories.size

    fun matches(nearby: NearbyBag): Boolean =
        (!hasDistanceLimit || nearby.distanceKm <= maxDistanceKm) &&
            (categories.isEmpty() || nearby.category in categories)

    /** Turns a category on, or off when it was already on. */
    fun toggle(category: StoreCategory): BagFilters = copy(
        categories = if (category in categories) categories - category else categories + category
    )

    companion object {
        const val MIN_DISTANCE_KM = 1
        const val MAX_DISTANCE_KM = 50
    }
}

/** One store on the filter map; [matches] is whether it has a bag that passes the filters. */
data class FilterPin(
    val storeId: String,
    val latitude: Double,
    val longitude: Double,
    val matches: Boolean
)
