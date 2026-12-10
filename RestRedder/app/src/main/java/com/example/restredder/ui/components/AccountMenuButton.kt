package com.example.restredder.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.restredder.R
import com.example.restredder.ui.home.HomeViewModel

/** Account icon for the top bar: shows who is logged in and offers "Log out". */
@Composable
fun AccountMenuButton(
    onLogOut: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }

    IconButton(onClick = { expanded = true }) {
        Icon(Icons.Filled.AccountCircle, stringResource(R.string.account_menu))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (state.name.isNotBlank()) {
                Text(state.name, style = MaterialTheme.typography.titleMedium)
            }
            if (state.email.isNotBlank()) {
                Text(
                    state.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = {
                Text(stringResource(R.string.logout_button), color = MaterialTheme.colorScheme.error)
            },
            onClick = {
                expanded = false
                viewModel.logout()
                onLogOut()
            }
        )
    }
}
