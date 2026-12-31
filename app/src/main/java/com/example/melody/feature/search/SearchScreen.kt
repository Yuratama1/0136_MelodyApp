package com.example.melody.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogSearchResults
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.EmptyMessage
import com.example.melody.feature.catalog.ErrorMessage
import com.example.melody.feature.catalog.LoadingMessage
import com.example.melody.feature.catalog.ScreenHeading
import com.example.melody.feature.catalog.SongRow
import com.example.melody.feature.player.PlaybackViewModel
import com.example.melody.feature.catalog.CatalogArtwork

@Composable
fun SearchScreen(viewModel: CatalogViewModel, playbackViewModel: PlaybackViewModel) {
    val state by viewModel.search.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ScreenHeading("Cari musik", "Temukan lagu, artis, atau album dalam katalog.")
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Kata kunci") },
                    singleLine = true,
                )
                Button(
                    onClick = { keyboard?.hide(); viewModel.search(query) },
                    enabled = query.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cari di katalog") }
            }
        }
        when (val current = state) {
            UiState.Loading -> item { LoadingMessage("Mencari katalog…") }
            UiState.Empty -> if (query.isNotBlank()) item {
                EmptyMessage("Belum ada hasil", "Coba kata kunci lain atau periksa kembali ejaannya.")
            }
            is UiState.Error -> item { ErrorMessage(current.message) { viewModel.search(query) } }
            is UiState.Success -> searchContent(current.data, viewModel, playbackViewModel)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.searchContent(
    results: CatalogSearchResults,
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
) {
    if (results.songs.isEmpty() && results.artists.isEmpty() && results.albums.isEmpty()) {
        item { EmptyMessage("Belum ada hasil", "Coba kata kunci lain atau periksa kembali ejaannya.") }
        return
    }
    if (results.songs.isNotEmpty()) {
        item { Text("Lagu", style = MaterialTheme.typography.titleLarge) }
        items(results.songs, key = { "song-${it.id}" }) { song ->
            SongRow(song, onPlay = { playbackViewModel.play(song) }) {
                TextButton(onClick = { viewModel.setFavorite(song.id, true) }) { Text("♡") }
            }
        }
    }
    if (results.artists.isNotEmpty()) {
        item { Text("Artis", style = MaterialTheme.typography.titleLarge) }
        items(results.artists, key = { "artist-${it.id}" }) { artist ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CatalogArtwork("artist", artist.id, viewModel, "Gambar ${artist.name}")
                Text(artist.name, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (results.albums.isNotEmpty()) {
        item { Text("Album", style = MaterialTheme.typography.titleLarge) }
        items(results.albums, key = { "album-${it.id}" }) { album ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CatalogArtwork("artwork", album.id, viewModel, "Sampul ${album.title}")
                Text(album.title, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
