package com.example.restredder.data.repository

import android.content.Context
import com.example.restredder.data.local.AppDatabase
import com.example.restredder.data.local.FavoriteStore
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The customer's favorite stores, saved in Room (no Firestore). */
class FavoritesRepository(
    context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val dao = AppDatabase.get(context).favoriteStoreDao()

    fun currentCustomerId(): String? = auth.currentUser?.uid

    fun observeFavorites(customerId: String): Flow<List<FavoriteStore>> = dao.observe(customerId)

    fun observeFavoriteIds(customerId: String): Flow<Set<String>> =
        dao.observe(customerId).map { favorites -> favorites.map { it.storeId }.toSet() }

    suspend fun add(customerId: String, storeId: String, name: String, address: String, city: String) {
        dao.insert(FavoriteStore(customerId, storeId, name, address, city, System.currentTimeMillis()))
    }

    // Keeps the saved row up to date when the store changes; does nothing if it is not a favorite.
    suspend fun refresh(customerId: String, storeId: String, name: String, address: String, city: String) =
        dao.update(customerId, storeId, name, address, city)

    suspend fun remove(customerId: String, storeId: String) = dao.delete(customerId, storeId)
}
