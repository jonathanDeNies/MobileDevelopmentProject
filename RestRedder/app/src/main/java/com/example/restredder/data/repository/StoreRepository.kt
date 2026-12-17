package com.example.restredder.data.repository

import com.example.restredder.data.model.Store
import com.example.restredder.data.model.StoreCategory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.tasks.await

class StoreRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    suspend fun createStore(
        name: String,
        category: StoreCategory,
        latitude: Double,
        longitude: Double,
        address: String,
        city: String,
        photoBase64: String
    ): Result<Unit> {
        return try {
            val uid = auth.currentUser?.uid
                ?: throw AuthException(AuthError.UNKNOWN)

            val store = Store(
                ownerId = uid,
                name = name.trim(),
                category = category.key,
                latitude = latitude,
                longitude = longitude,
                address = address,
                city = city,
                photoBase64 = photoBase64
            )

            firestore.collection("stores")
                .add(store)
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes a store together with all of its bags.
     * Firestore rules only allow this for the owner.
     * Bags are deleted in batches (max 500 writes per batch); the store itself goes
     * in the last batch, so bag rules that look up the store still see it.
     */
    suspend fun deleteStore(storeId: String): Result<Unit> {
        return try {
            val storeRef = firestore.collection("stores").document(storeId)
            val bagRefs = firestore.collection("bags")
                .whereEqualTo("storeId", storeId)
                .get()
                .await()
                .documents
                .map { it.reference }

            val chunks = bagRefs.chunked(MAX_BATCH_WRITES - 1)
            chunks.dropLast(1).forEach { chunk ->
                firestore.batch().apply { chunk.forEach { delete(it) } }.commit().await()
            }
            firestore.batch().apply {
                chunks.lastOrNull()?.forEach { delete(it) }
                delete(storeRef)
            }.commit().await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Moves a store and all of its bags (bags copy the store location when published).
     * Only the location fields change; Firestore rules only allow this for the owner.
     * Needs internet: the bags are read from the server so none are missed, and nothing
     * is written when offline.
     */
    suspend fun updateStoreLocation(
        storeId: String,
        latitude: Double,
        longitude: Double,
        address: String,
        city: String
    ): Result<Unit> {
        return try {
            val storeRef = firestore.collection("stores").document(storeId)
            val location = GeoPoint(latitude, longitude)
            val bagRefs = firestore.collection("bags")
                .whereEqualTo("storeId", storeId)
                .get(Source.SERVER)
                .await()
                .documents
                .map { it.reference }

            val chunks = bagRefs.chunked(MAX_BAGS_PER_MOVE)
            chunks.dropLast(1).forEach { chunk ->
                firestore.batch().apply { chunk.forEach { update(it, "location", location) } }.commit().await()
            }
            firestore.batch().apply {
                chunks.lastOrNull()?.forEach { update(it, "location", location) }
                update(
                    storeRef,
                    mapOf(
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "address" to address,
                        "city" to city
                    )
                )
            }.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Live list of all stores (for customers). */
    fun observeAllStores(): Flow<List<Store>> =
        firestore.collection("stores").snapshots()
            .map { snapshot -> snapshot.toObjects(Store::class.java) }

    /** Live store; null when it was deleted. */
    fun observeStore(storeId: String): Flow<Store?> =
        firestore.collection("stores").document(storeId).snapshots()
            .map { snapshot -> snapshot.toObject(Store::class.java) }

    /**
     * Live list of the logged-in merchant's stores, sorted by name.
     * Emits again whenever a store is added, changed or removed.
     * Sorted in the app, so Firestore doesn't need a composite index.
     */
    fun observeMyStores(): Flow<List<Store>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = firestore.collection("stores")
            .whereEqualTo("ownerId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val stores = snapshot?.toObjects(Store::class.java).orEmpty()
                trySend(stores.sortedBy { it.name.lowercase() })
            }

        awaitClose { registration.remove() }
    }

    private companion object {
        const val MAX_BATCH_WRITES = 500

        // Each bag write costs 2 security-rule look-ups (isMerchant + ownsStore) and a batched
        // write may use at most 20. If the bag rules gain a look-up, this number must drop.
        const val MAX_BAGS_PER_MOVE = 10
    }
}
