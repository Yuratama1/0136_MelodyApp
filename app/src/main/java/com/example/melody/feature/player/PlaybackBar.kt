package com.example.melody.feature.player

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.feature.catalog.formatDuration

@Composable
fun PlaybackBar(
    viewModel: PlaybackViewModel,
    onOpenNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val song = state.song ?: state.queue.getOrNull(state.currentQueueIndex) ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(onClick = onOpenNowPlaying).padding(vertical = 4.dp),
                ) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        state.message ?: state.historyMessage ?: if (state.isBuffering) "Memuat audio…" else
                            "${formatDuration(state.positionMs.toInt())} / ${formatDuration((state.durationMs.takeIf { it > 0 } ?: song.duration.toLong()).toInt())}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = { if (state.message != null) viewModel.retryCurrentTrack() else viewModel.toggle() },
                    enabled = !state.isBuffering,
                ) {
                    Text(if (state.message != null) "Coba" else if (state.isPlaying) "Jeda" else "Putar")
                }
                TextButton(onClick = onOpenQueue) { Text("Queue") }
                TextButton(
                    onClick = viewModel::next,
                    enabled = !state.isBuffering && state.canAdvance,
                ) { Text("Next") }
                TextButton(onClick = viewModel::stop, modifier = Modifier.semantics {
                    contentDescription = "Stop dan tutup mini-player"
                }) { Text("Stop") }
            }
            if (state.isBuffering) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                val duration = (state.durationMs.takeIf { it > 0 } ?: song.duration.toLong()).coerceAtLeast(1L)
                LinearProgressIndicator(
                    progress = { (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenNowPlaying),
                )
            }
            if (state.historyRetryAvailable) {
                TextButton(onClick = viewModel::retryHistory) { Text("Coba simpan riwayat lagi") }
            }
        }
    }
}
