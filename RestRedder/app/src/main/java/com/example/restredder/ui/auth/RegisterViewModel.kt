package com.example.restredder.ui.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.repository.AuthError
import com.example.restredder.data.repository.AuthException
import com.example.restredder.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RegisterUiState(
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    @StringRes val errorMessageRes: Int? = null
)

class RegisterViewModel : ViewModel() {

    private val repository = AuthRepository()

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState = _uiState.asStateFlow()

    fun register(
        name: String,
        email: String,
        password: String,
        role: String
    ) {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.value = RegisterUiState(
                isLoading = true
            )

            val result = repository.register(
                name, email, password, role
            )

            _uiState.value = result.fold(
                onSuccess = { RegisterUiState(isSuccess = true) },
                onFailure = { RegisterUiState(errorMessageRes = it.toMessageRes()) }
            )
        }
    }

    // A badly formatted email comes back from Firebase as "invalid credentials".
    @StringRes
    private fun Throwable.toMessageRes(): Int =
        when ((this as? AuthException)?.error) {
            AuthError.EMAIL_IN_USE -> R.string.error_email_in_use
            AuthError.WEAK_PASSWORD -> R.string.error_weak_password
            AuthError.INVALID_CREDENTIALS -> R.string.error_invalid_email
            AuthError.NETWORK -> R.string.error_network
            AuthError.TOO_MANY_REQUESTS -> R.string.error_too_many_requests
            else -> R.string.error_register_failed
        }
}
