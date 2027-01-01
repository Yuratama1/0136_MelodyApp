package com.example.melody.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.LibrarySnapshot
import com.example.melody.data.repository.catalog.CatalogSnapshot
import com.example.melody.feature.catalog.CatalogArtwork
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.EmptyMessage
import com.example.melody.feature.catalog.formatDuration

@Composable
fun NowPlayingScreen(
    playbackViewModel: PlaybackViewModel,
    catalogViewModel: CatalogViewModel,
    onOpenQueue: () -> Unit,
) {
    val state by playbackViewModel.state.collectAsStateWithLifecycle()
    val libraryState by catalogViewModel.library.collectAsStateWithLifecycle()
    val catalogState by catalogViewModel.home.collectAsStateWithLifecycle()
    val song = state.song
    if (song == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            EmptyMessage("Belum ada lagu aktif", "Putar lagu dari Home, Search, atau Library untuk membuka pemutar.")
        }
        return
    }
    val library = (libraryState as? UiState.Success<LibrarySnapshot>)?.data
    val catalog = (catalogState as? UiState.Success<CatalogSnapshot>)?.data
    val artistName = catalog?.artists?.firstOrNull { it.id == song.artistId }?.name ?: "Artis katalog"
    val isFavorite = library?.favoriteSongs?.any { it.id == song.id } == true
    val duration = state.durationMs.takeIf { it > 0 } ?: song.duration.toLong()
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Text("NOW PLAYING", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (song.albumId != null) CatalogArtwork("artwork", song.albumId, catalogViewModel, "Artwork ${song.title}")
        Text(song.title, style = MaterialTheme.typography.headlineSmall)
        Text(artistName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = state.positionMs.coerceIn(0L, duration).toFloat(),
            onValueChange = { playbackViewModel.seekTo(it.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            modifier = Modifier.fillMaxWidth(),
            enabled = duration > 0,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(state.positionMs.toInt()))
            Text(formatDuration(duration.toInt()))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = playbackViewModel::previous) { Text("Sebelum") }
            Button(onClick = playbackViewModel::toggle, enabled = state.message == null && !state.isBuffering) {
                Text(if (state.isBuffering) "Memuat" else if (state.isPlaying) "Jeda" else "Putar")
            }
            TextButton(onClick = playbackViewModel::next) { Text("Lanjut") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { catalogViewModel.setFavorite(song.id, !isFavorite) }) {
                Text(if (isFavorite) "Hapus Favorit" else "Favorit")
            }
            TextButton(onClick = playbackViewModel::toggleShuffle) {
                Text(if (state.shuffleEnabled) "Shuffle aktif" else "Shuffle")
            }
            TextButton(onClick = playbackViewModel::cycleRepeat) { Text("Repeat ${state.repeatMode.name}") }
        }
        TextButton(onClick = onOpenQueue) { Text("Buka Queue (${state.queue.size})") }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.historyMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.historyRetryAvailable) TextButton(onClick = playbackViewModel::retryHistory) { Text("Coba simpan riwayat lagi") }
    }
}

@Composable
fun PlaybackQueueScreen(viewModel: PlaybackViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Queue", style = MaterialTheme.typography.headlineMedium)
        val current = state.queue.getOrNull(state.currentQueueIndex)
        if (current == null) {
            EmptyMessage("Queue kosong", "Putar lagu untuk memulai antrean sementara.")
        } else {
            Text("Sedang diputar", style = MaterialTheme.typography.titleMedium)
            Text(current.title, style = MaterialTheme.typography.titleLarge)
            Text("Berikutnya", style = MaterialTheme.typography.titleMedium)
            if (state.currentQueueIndex >= state.queue.lastIndex) {
                Text("Belum ada lagu berikutnya.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                state.queue.forEachIndexed { index, song ->
                    if (index > state.currentQueueIndex) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { viewModel.selectQueue(index) }, modifier = Modifier.weight(1f)) {
                                Text("${index - state.currentQueueIndex}. ${song.title}")
                            }
                            TextButton(onClick = { viewModel.removeUpcoming(index) }) { Text("Hapus") }
                        }
                    }
                }
            }
            TextButton(onClick = viewModel::clearUpcoming, enabled = state.currentQueueIndex < state.queue.lastIndex) {
                Text("Bersihkan lagu berikutnya")
            }
        }
    }
}
