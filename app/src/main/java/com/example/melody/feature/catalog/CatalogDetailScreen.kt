package com.example.melody.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogDetail
import com.example.melody.feature.player.PlaybackViewModel

@Composable
fun CatalogDetailScreen(
    kind: String,
    id: String,
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.detail.collectAsStateWithLifecycle()
    LaunchedEffect(kind, id) { viewModel.openDetail(kind, id) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("Kembali") } }
        when (val current = state) {
            UiState.Loading -> item { LoadingMessage("Memuat detail katalog…") }
            UiState.Empty -> item { EmptyMessage("Detail belum tersedia", "Data detail tidak ditemukan.") }
            is UiState.Error -> item { ErrorMessage(current.message) { viewModel.openDetail(kind, id) } }
            is UiState.Success -> when (val detail = current.data) {
                is CatalogDetail.Song -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(detail.song.title, style = MaterialTheme.typography.headlineMedium)
                            Text("Artis: ${detail.artist?.name ?: "Tidak tersedia"}")
                            Text("Album: ${detail.album?.title ?: "Tidak ada album"}")
                            Text("Genre: ${detail.genre?.name ?: "Tidak ada genre"}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { playbackViewModel.play(detail.song) }) { Text("Putar") }
                                TextButton(onClick = { playbackViewModel.addToQueue(detail.song) }) { Text("Tambah ke Queue") }
                            }
                        }
                    }
                }
                is CatalogDetail.Artist -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(detail.artist.name, style = MaterialTheme.typography.headlineMedium)
                            detail.artist.bio?.takeIf(String::isNotBlank)?.let { Text(it) }
                            Text("Album", style = MaterialTheme.typography.titleLarge)
                            if (detail.albums.isEmpty()) Text("Belum ada album.")
                            detail.albums.forEach { Text(it.title) }
                            Text("Lagu", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    items(detail.songs, key = { "artist-song-${it.id}" }) { song ->
                        SongRow(song, onPlay = { playbackViewModel.play(song) }) {
                            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
                        }
                    }
                }
                is CatalogDetail.Album -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(detail.album.title, style = MaterialTheme.typography.headlineMedium)
                            Text("Artis: ${detail.artist?.name ?: "Tidak tersedia"}")
                            detail.album.releaseYear?.let { Text("Tahun rilis: $it") }
                            if (detail.songs.isNotEmpty()) {
                                Button(onClick = { playbackViewModel.playQueue(detail.songs) }) { Text("Putar album") }
                            }
                        }
                    }
                    items(detail.songs, key = { "album-song-${it.id}" }) { song ->
                        SongRow(song, onPlay = { playbackViewModel.playQueue(detail.songs, detail.songs.indexOf(song)) }) {
                            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
                        }
                    }
                }
                is CatalogDetail.Genre -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(detail.genre.name, style = MaterialTheme.typography.headlineMedium)
                            detail.genre.description?.takeIf(String::isNotBlank)?.let { Text(it) }
                            Text("Lagu", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    items(detail.songs, key = { "genre-song-${it.id}" }) { song ->
                        SongRow(song, onPlay = { playbackViewModel.play(song) }) {
                            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
                        }
                    }
                }
            }
        }
    }
}
