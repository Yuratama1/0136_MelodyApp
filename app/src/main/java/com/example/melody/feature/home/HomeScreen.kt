package com.example.melody.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogSnapshot
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.EmptyMessage
import com.example.melody.feature.catalog.ErrorMessage
import com.example.melody.feature.catalog.LoadingMessage
import com.example.melody.feature.catalog.ScreenHeading
import com.example.melody.feature.catalog.SongRow
import com.example.melody.feature.player.PlaybackViewModel
import com.example.melody.feature.catalog.CatalogArtwork

@Composable
fun HomeScreen(viewModel: CatalogViewModel, playbackViewModel: PlaybackViewModel) {
    val state by viewModel.home.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MELODY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ScreenHeading("Musik yang terasa dekat", "Jelajahi koleksi yang tersedia di katalog Melody.")
            }
        }
        when (val current = state) {
            UiState.Loading -> item { LoadingMessage() }
            UiState.Empty -> item { EmptyMessage("Katalog masih kosong", "Lagu dan koleksi akan muncul di sini setelah tersedia di backend.") }
            is UiState.Error -> item { ErrorMessage(current.message, viewModel::refreshHome) }
            is UiState.Success -> catalogContent(current.data, viewModel, playbackViewModel)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.catalogContent(
    snapshot: CatalogSnapshot,
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
) {
    item { Text("Lagu", style = MaterialTheme.typography.titleLarge) }
    if (snapshot.songs.isEmpty()) {
        item { EmptyMessage("Belum ada lagu", "Katalog belum memiliki lagu untuk ditampilkan.") }
    } else {
        items(snapshot.songs, key = { it.id }) { song ->
            SongRow(
                song,
                onPlay = { playbackViewModel.play(song) },
                artwork = snapshot.albums.firstOrNull { it.id == song.albumId }?.let { album ->
                    { CatalogArtwork("artwork", album.id, viewModel, "Sampul ${album.title}") }
                },
            ) {
                TextButton(onClick = { viewModel.setFavorite(song.id, true) }) { Text("♡") }
            }
        }
    }
    item {
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Koleksi", style = MaterialTheme.typography.titleLarge)
            Text(
                "${snapshot.artists.size} artis · ${snapshot.albums.size} album · ${snapshot.genres.size} genre",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
