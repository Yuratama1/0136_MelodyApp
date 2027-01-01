package com.example.melody.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.melody.feature.auth.DisplayNameValidator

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
    var editError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Profil", style = MaterialTheme.typography.headlineMedium)
        Text("Informasi akun dan akses Melody", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when (val current = profileState) {
            UiState.Loading -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                CircularProgressIndicator(Modifier.padding(24.dp))
            }
            UiState.Empty -> Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Text("Profil belum tersedia.", Modifier.padding(20.dp))
            }
            is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(current.message)
                Button(onClick = catalogViewModel::refreshProfile) { Text("Muat ulang profil") }
            }
            is UiState.Success -> {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("NAMA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(current.data.displayName, style = MaterialTheme.typography.headlineSmall)
                        Text(session?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (current.data.role == "admin") "Admin" else "User",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (current.data.role == "admin") {
                    Button(onClick = onOpenAdminCatalog, modifier = Modifier.fillMaxWidth()) { Text("Dashboard Admin") }
                }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Pengaturan profil", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = {
                            displayName = current.data.displayName
                            editError = null
                            showEdit = true
                        }) { Text("Ubah nama tampilan") }
                    }
                }
            }
        }
        Button(
            onClick = viewModel::logout,
            enabled = logoutState !is UiState.Loading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (logoutState is UiState.Loading) {
                CircularProgressIndicator()
            } else {
                Text("Logout")
            }
        }
        (logoutState as? UiState.Error)?.let { Text(it.message, color = MaterialTheme.colorScheme.error) }
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("Nama tampilan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it; editError = null },
                        label = { Text("3–50 karakter") },
                        singleLine = true,
                    )
                    editError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    editError = DisplayNameValidator.validate(displayName)
                    if (editError == null) {
                        catalogViewModel.updateDisplayName(displayName.trim())
                        showEdit = false
                    }
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("Batal") } },
        )
    }
}
