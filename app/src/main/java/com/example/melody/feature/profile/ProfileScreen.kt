package com.example.melody.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.session.AuthState
import com.example.melody.feature.auth.AuthViewModel

@Composable
fun ProfileScreen(viewModel: AuthViewModel) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val logoutState by viewModel.logoutState.collectAsStateWithLifecycle()
    val session = (authState as? AuthState.Authenticated)?.session

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text("Profile")
        session?.displayName?.takeIf(String::isNotBlank)?.let { Text(it) }
        session?.email?.let { Text(it) }
        Button(
            onClick = viewModel::logout,
            enabled = logoutState !is UiState.Loading,
        ) {
            if (logoutState is UiState.Loading) {
                CircularProgressIndicator()
            } else {
                Text("Logout")
            }
        }
    }
}
