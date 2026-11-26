package com.example.restredder.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.GeoPoint

@IgnoreExtraProperties
data class Bag(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val title: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val originalValue: Double = 0.0,
    val quantityTotal: Int = 0,
    val quantityLeft: Int = 0,
    val pickupStart: Timestamp? = null,
    val pickupEnd: Timestamp? = null,
    val active: Boolean = true,
    val location: GeoPoint? = null,
    val photoBase64: String = ""
)
