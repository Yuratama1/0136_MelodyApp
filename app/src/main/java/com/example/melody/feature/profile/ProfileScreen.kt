package com.example.melody.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.session.AuthState
import com.example.melody.feature.auth.AuthViewModel
import com.example.melody.feature.catalog.CatalogViewModel

@Composable
fun ProfileScreen(
    viewModel: AuthViewModel,
    catalogViewModel: CatalogViewModel,
    onOpenAdminCatalog: () -> Unit = {},
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val logoutState by viewModel.logoutState.collectAsStateWithLifecycle()
    val profileState by catalogViewModel.profile.collectAsStateWithLifecycle()
    val session = (authState as? AuthState.Authenticated)?.session
    val profile = (profileState as? UiState.Success)?.data
    var showEdit by rememberSaveable { mutableStateOf(false) }
    var displayName by rememberSaveable(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text("Akun", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
        when (val current = profileState) {
            UiState.Loading -> CircularProgressIndicator()
            UiState.Empty -> Text("Profil belum tersedia.")
            is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(current.message)
                Button(onClick = catalogViewModel::refreshProfile) { Text("Muat ulang profil") }
            }
            is UiState.Success -> {
                Text(current.data.displayName, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                Text(if (current.data.role == "admin") "Admin Melody" else "Pengguna Melody")
                if (current.data.role == "admin") {
                    TextButton(onClick = onOpenAdminCatalog) { Text("Dashboard katalog Admin") }
                }
                TextButton(onClick = { displayName = current.data.displayName; showEdit = true }) {
                    Text("Ubah nama tampilan")
                }
            }
        }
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

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("Nama tampilan") },
            text = {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("3–50 karakter") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = { catalogViewModel.updateDisplayName(displayName); showEdit = false }) {
                    Text("Simpan")
                }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("Batal") } },
        )
    }
}
