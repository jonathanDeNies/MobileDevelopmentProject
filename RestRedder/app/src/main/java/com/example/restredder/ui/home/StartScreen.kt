package com.example.restredder.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R

/** Waits for the user's role, then opens the merchant home or the customer's first tab. */
@Composable
fun StartScreen(
    onResolved: (isMerchant: Boolean) -> Unit,
    onLogOut: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // An unknown role (failed load) must not be treated as a customer.
    val roleKnown = uiState.role == "merchant" || uiState.role == "customer"

    LaunchedEffect(roleKnown) {
        if (roleKnown) onResolved(uiState.isMerchant)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (uiState.isLoading || roleKnown) {
            CircularProgressIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.start_error))
                Button(onClick = viewModel::load) { Text(stringResource(R.string.buyer_retry)) }
                TextButton(onClick = {
                    viewModel.logout()
                    onLogOut()
                }) { Text(stringResource(R.string.logout_button)) }
            }
        }
    }
}
