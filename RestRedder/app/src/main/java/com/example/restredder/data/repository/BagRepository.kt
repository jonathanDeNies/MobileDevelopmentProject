package com.example.restredder.data.repository

import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Store
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class BagOffer(
    val title: String,
    val description: String,
    val price: Double,
    val originalValue: Double,
    val quantity: Int,
    val pickupStart: Timestamp,
    val pickupEnd: Timestamp,
    val photoBase64: String
)

class StoreUnavailableException : Exception()
class BagUnavailableException : Exception()
class QuantityBelowReservationsException : Exception()

class BagRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val bags = firestore.collection("bags")

    suspend fun getOwnedStore(storeId: String): Store {
        val uid = auth.currentUser?.uid ?: throw StoreUnavailableException()
        val store = firestore.collection("stores").document(storeId)
            .get(Source.SERVER).await().toObject(Store::class.java)
        if (store == null || store.ownerId != uid) throw StoreUnavailableException()
        return store
    }

    fun observeStoreBags(storeId: String): Flow<List<Bag>> =
        observeBags(bags.whereEqualTo("storeId", storeId))
            .map { result -> result.sortedBy { it.pickupStart } }

    /** Live bag; null when it was deleted. */
    fun observeBag(bagId: String): Flow<Bag?> =
        bags.document(bagId).snapshots().map { snapshot -> snapshot.toObject(Bag::class.java) }

    fun observeActiveBags(): Flow<List<Bag>> = observeBags(bags.whereEqualTo("active", true))

    /** Online bags of one store, for customers (they may not read offline bags). */
    fun observeActiveStoreBags(storeId: String): Flow<List<Bag>> =
        observeBags(bags.whereEqualTo("storeId", storeId).whereEqualTo("active", true))
            .map { result -> result.sortedBy { it.pickupStart } }

    // Realtime: every change in Firestore emits a new list.
    private fun observeBags(query: Query): Flow<List<Bag>> =
        query.snapshots().map { snapshot -> snapshot.toObjects(Bag::class.java) }

    suspend fun getBagForEdit(storeId: String, bagId: String): Bag {
        getOwnedStore(storeId)
        val bag = bags.document(bagId).get(Source.SERVER).await().toObject(Bag::class.java)
        if (bag == null || bag.storeId != storeId || !bag.active) throw BagUnavailableException()
        return bag
    }

    suspend fun update(storeId: String, bagId: String, offer: BagOffer) {
        updateOwnedBag(storeId, bagId) { bag ->
            val reserved = bag.quantityTotal - bag.quantityLeft
            if (offer.quantity < reserved) throw QuantityBelowReservationsException()
            // The photo is large: only send it when it changed.
            val photo = if (offer.photoBase64 != bag.photoBase64) {
                mapOf("photoBase64" to offer.photoBase64)
            } else {
                emptyMap()
            }
            offerFields(offer) + photo + ("quantityLeft" to (offer.quantity - reserved))
        }
    }

    suspend fun setActive(storeId: String, bagId: String, active: Boolean) {
        withOwnedBag(storeId, bagId) { transaction, bagRef, bag ->
            if (bag.active != active) transaction.update(bagRef, "active", active)
        }
    }

    suspend fun delete(storeId: String, bagId: String) {
        withOwnedBag(storeId, bagId) { transaction, bagRef, _ ->
            transaction.delete(bagRef)
        }
    }

    private suspend fun updateOwnedBag(
        storeId: String,
        bagId: String,
        changes: (Bag) -> Map<String, Any>
    ) {
        withOwnedBag(storeId, bagId) { transaction, bagRef, bag ->
            if (!bag.active) throw BagUnavailableException()
            transaction.update(bagRef, changes(bag))
        }
    }

    private suspend fun withOwnedBag(
        storeId: String,
        bagId: String,
        action: (Transaction, DocumentReference, Bag) -> Unit
    ) {
        val uid = auth.currentUser?.uid ?: throw StoreUnavailableException()
        val storeRef = firestore.collection("stores").document(storeId)
        val bagRef = bags.document(bagId)
        firestore.runTransaction { transaction ->
            val store = transaction.get(storeRef).toObject(Store::class.java)
            if (store == null || store.ownerId != uid) throw StoreUnavailableException()
            val bag = transaction.get(bagRef).toObject(Bag::class.java)
            if (bag == null || bag.storeId != storeId) throw BagUnavailableException()
            action(transaction, bagRef, bag)
        }.await()
    }

    suspend fun publish(storeId: String, offer: BagOffer) {
        val uid = auth.currentUser?.uid ?: throw StoreUnavailableException()
        val storeRef = firestore.collection("stores").document(storeId)
        val bagRef = bags.document()

        firestore.runTransaction { transaction ->
            val store = transaction.get(storeRef).toObject(Store::class.java)
            if (store == null || store.ownerId != uid) throw StoreUnavailableException()

            transaction.set(
                bagRef,
                offerFields(offer) + mapOf(
                    "photoBase64" to offer.photoBase64,
                    "storeId" to storeId,
                    "storeName" to store.name,
                    "quantityLeft" to offer.quantity,
                    "location" to GeoPoint(store.latitude, store.longitude),
                    "active" to true
                )
            )
        }.await()
    }

    private fun offerFields(offer: BagOffer): Map<String, Any> = mapOf(
        "title" to offer.title,
        "description" to offer.description,
        "price" to offer.price,
        "originalValue" to offer.originalValue,
        "quantityTotal" to offer.quantity,
        "pickupStart" to offer.pickupStart,
        "pickupEnd" to offer.pickupEnd
    )
}
