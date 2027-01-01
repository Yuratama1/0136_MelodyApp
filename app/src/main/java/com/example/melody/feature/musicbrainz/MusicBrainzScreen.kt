package com.example.melody.feature.musicbrainz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.melody.feature.catalog.CatalogDraft
import com.example.melody.feature.catalog.candidateDraft
import kotlinx.serialization.json.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.remote.musicbrainz.MusicBrainzSearchResponse
import com.example.melody.feature.catalog.EmptyMessage

@Composable
fun MusicBrainzScreen(viewModel: MusicBrainzViewModel, onBack: () -> Unit, onApplyCandidate: (CatalogDraft) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var entity by rememberSaveable { mutableStateOf("artist") }
    var entityExpanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onBack) { Text("Kembali") }
                Text("Cari metadata MusicBrainz", style = MaterialTheme.typography.headlineMedium)
                Text("Hasil hanya ditampilkan untuk ditinjau. MusicBrainz tidak menyediakan file audio.")
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { entityExpanded = true }) {
                            Text("Jenis: ${entity.replaceFirstChar(Char::uppercase)}")
                        }
                        DropdownMenu(expanded = entityExpanded, onDismissRequest = { entityExpanded = false }) {
                            listOf("artist", "release", "recording").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(entityLabel(option)) },
                                    onClick = {
                                        entityExpanded = false
                                        if (entity != option) viewModel.clear()
                                        entity = option
                                    },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Kata kunci atau MBID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = { viewModel.search(entity, query) },
                    enabled = query.isNotBlank() && state !is UiState.Loading,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cari") }
            }
        }
        when (val current = state) {
            UiState.Empty -> item { EmptyMessage("Belum ada pencarian", "Masukkan kata kunci untuk mencari artis, album, atau rekaman.") }
            UiState.Loading -> item { Text("Menghubungi MusicBrainz…", Modifier.padding(vertical = 24.dp)) }
            is UiState.Error -> item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.message, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { viewModel.search(entity, query) }) { Text("Coba lagi") }
                }
            }
            is UiState.Success -> resultContent(current.data, entity, viewModel, onApplyCandidate)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.resultContent(
    response: MusicBrainzSearchResponse,
    entity: String,
    viewModel: MusicBrainzViewModel,
    onApplyCandidate: (CatalogDraft) -> Unit,
) {
    item {
        Text(
            when (response.status) {
                "completed" -> "Hasil siap ditinjau${response.source?.let { " · $it" }.orEmpty()}"
                "queued", "processing" -> "Pencarian masih antre atau diproses. Perbarui status untuk mencoba lagi."
                "failed" -> "Pencarian gagal di layanan metadata. Coba lagi atau periksa log backend."
                else -> "Status: ${response.status}"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        if ((response.status == "queued" || response.status == "processing") && response.jobId != null) {
            TextButton(onClick = { viewModel.refresh(response.jobId) }) { Text("Perbarui status") }
        }
    }
    if (response.status != "completed") return
    val root = response.result as? JsonObject
    val rows = (root?.get(entity+"s") as? JsonArray)?.toList() ?: listOfNotNull(root)
    val candidates = rows.filterIsInstance<JsonObject>().mapNotNull { row ->
        candidateDraft(entity,row)?.let { it to row }
    }
    if (candidates.isEmpty()) item { Text("Tidak ada kandidat yang valid.") }
    items(candidates) { (draft,row) ->
        Column {
            Text(draft.label, style=MaterialTheme.typography.titleMedium)
            Text(listOfNotNull(draft.credit.takeIf { it.isNotBlank() },row["date"],row["country"],row["disambiguation"]).joinToString(" · "))
            Text("MBID: "+row["id"]?.jsonPrimitive?.content)
            OutlinedButton(onClick={ onApplyCandidate(draft) }) { Text("Tinjau di form baru") }
        }
    }
}

private fun entityLabel(entity: String): String = when (entity) {
    "artist" -> "Artist / Artis"
    "release" -> "Release / Album"
    else -> "Recording / Lagu"
}
