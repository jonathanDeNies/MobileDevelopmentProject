package com.example.restredder.data.repository

import com.example.restredder.data.model.Store
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.tasks.await

data class BagOffer(
    val title: String,
    val description: String,
    val price: Double,
    val originalValue: Double,
    val quantity: Int,
    val pickupStart: Timestamp,
    val pickupEnd: Timestamp
)

class StoreUnavailableException : Exception()

class BagRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    suspend fun publish(storeId: String, offer: BagOffer) {
        val uid = auth.currentUser?.uid ?: throw StoreUnavailableException()
        val storeRef = firestore.collection("stores").document(storeId)
        val bagRef = firestore.collection("bags").document()

        firestore.runTransaction { transaction ->
            val store = transaction.get(storeRef).toObject(Store::class.java)
            if (store == null || store.ownerId != uid) throw StoreUnavailableException()

            transaction.set(
                bagRef,
                mapOf(
                    "storeId" to storeId,
                    "storeName" to store.name,
                    "title" to offer.title,
                    "description" to offer.description,
                    "price" to offer.price,
                    "originalValue" to offer.originalValue,
                    "quantityTotal" to offer.quantity,
                    "quantityLeft" to offer.quantity,
                    "pickupStart" to offer.pickupStart,
                    "pickupEnd" to offer.pickupEnd,
                    "location" to GeoPoint(store.latitude, store.longitude),
                    "active" to true
                )
            )
        }.await()
    }
}
