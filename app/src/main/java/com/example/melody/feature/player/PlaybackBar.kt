package com.example.melody.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.feature.catalog.formatDuration

@Composable
fun PlaybackBar(
    viewModel: PlaybackViewModel,
    onOpenNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val song = state.song ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(onClick = onOpenNowPlaying).padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        state.message ?: state.historyMessage ?: if (state.isBuffering) "Memuat audio…" else
                            "${formatDuration(state.positionMs.toInt())} / ${formatDuration((state.durationMs.takeIf { it > 0 } ?: song.duration.toLong()).toInt())}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
                TextButton(onClick = viewModel::previous) { Text("Sebelum") }
                TextButton(onClick = viewModel::toggle, enabled = state.message == null) {
                    Text(if (state.isPlaying) "Jeda" else "Putar")
                }
                TextButton(onClick = viewModel::next) { Text("Lanjut") }
                TextButton(onClick = onOpenQueue) { Text("Queue") }
                TextButton(onClick = viewModel::stop) { Text("Tutup") }
            }
            if (state.isBuffering) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.historyRetryAvailable) {
                TextButton(onClick = viewModel::retryHistory) { Text("Coba simpan riwayat lagi") }
            }
        }
    }
}
