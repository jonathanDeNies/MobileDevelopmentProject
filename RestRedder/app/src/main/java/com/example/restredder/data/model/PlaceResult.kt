package com.example.restredder.data.model

data class PlaceResult(
    val latitude: Double,
    val longitude: Double,
    val address: String,
    // Municipality (Nominatim city, town or village); "" when unknown.
    val city: String = ""
)
