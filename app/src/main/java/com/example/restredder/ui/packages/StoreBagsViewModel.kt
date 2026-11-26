package com.example.restredder.ui.packages

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.model.Bag
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.ui.packages.CreateBagViewModel.Companion.STORE_ID
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoreBagsUiState(
    val storeName: String? = null,
    val bags: List<Bag> = emptyList(),
    val isLoading: Boolean = true,
    val bagToRemove: Bag? = null,
    val isRemoving: Boolean = false,
    @get:StringRes val errorRes: Int? = null,
    @get:StringRes val removeErrorRes: Int? = null
)

class StoreBagsViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val storeId: String = checkNotNull(savedStateHandle[STORE_ID])
    private val repository = BagRepository()
    private val _uiState = MutableStateFlow(StoreBagsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val store = repository.getOwnedStore(storeId)
                _uiState.update { it.copy(storeName = store.name) }
                repository.observeStoreBags(storeId).collect { bags ->
                    _uiState.update { it.copy(bags = bags, isLoading = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = R.string.bag_error_list) }
            }
        }
    }

    fun requestRemoval(bag: Bag) {
        _uiState.update { it.copy(bagToRemove = bag, removeErrorRes = null) }
    }

    fun dismissRemoval() {
        if (!_uiState.value.isRemoving) {
            _uiState.update { it.copy(bagToRemove = null, removeErrorRes = null) }
        }
    }

    fun confirmRemoval() {
        val state = _uiState.value
        val bag = state.bagToRemove ?: return
        if (state.isRemoving) return
        _uiState.update { it.copy(isRemoving = true, removeErrorRes = null) }
        viewModelScope.launch {
            try {
                repository.takeOffline(storeId, bag.id)
                _uiState.update { it.copy(isRemoving = false, bagToRemove = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is FirebaseFirestoreException &&
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                ) R.string.bag_error_manage_permission else R.string.bag_error_remove
                _uiState.update { it.copy(isRemoving = false, removeErrorRes = error) }
            }
        }
    }
}
