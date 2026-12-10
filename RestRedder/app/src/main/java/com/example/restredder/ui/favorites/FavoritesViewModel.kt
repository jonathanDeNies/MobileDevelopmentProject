package com.example.restredder.ui.favorites

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.data.local.FavoriteStore
import com.example.restredder.data.repository.FavoritesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FavoritesUiState(
    val isLoading: Boolean = true,
    // Newest first.
    val favorites: List<FavoriteStore> = emptyList()
)

class FavoritesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FavoritesRepository(application)
    private val customerId = repository.currentCustomerId()
    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState = _uiState.asStateFlow()

    init {
        if (customerId == null) {
            _uiState.update { it.copy(isLoading = false) }
        } else {
            viewModelScope.launch {
                repository.observeFavorites(customerId).collect { favorites ->
                    _uiState.update { it.copy(isLoading = false, favorites = favorites) }
                }
            }
        }
    }

    fun remove(storeId: String) {
        val id = customerId ?: return
        viewModelScope.launch { repository.remove(id, storeId) }
    }
}
