package com.example.melody.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.remote.catalog.dto.PlaylistDto
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.repository.catalog.PlaylistContents
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.EmptyMessage
import com.example.melody.feature.catalog.ErrorMessage
import com.example.melody.feature.catalog.LoadingMessage
import com.example.melody.feature.catalog.ScreenHeading
import com.example.melody.feature.catalog.SongRow
import com.example.melody.feature.player.PlaybackViewModel

@Composable
fun LibraryScreen(viewModel: CatalogViewModel, playbackViewModel: PlaybackViewModel) {
    val state by viewModel.library.collectAsStateWithLifecycle()
    val playlistState by viewModel.playlistContents.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var playlistName by rememberSaveable { mutableStateOf("") }
    var songToAdd by rememberSaveable { mutableStateOf<SongDto?>(null) }
    val library = (state as? UiState.Success)?.data

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScreenHeading("Koleksi kamu", "Playlist dan lagu favoritmu, tersimpan di akunmu.")
                Button(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Buat playlist")
                }
            }
        }
        when (val current = state) {
            UiState.Loading -> item { LoadingMessage("Memuat koleksi…") }
            UiState.Empty -> item { EmptyMessage("Koleksi masih kosong", "Buat playlist atau simpan lagu favorit untuk menemukannya di sini.") }
            is UiState.Error -> item { ErrorMessage(current.message, viewModel::refreshLibrary) }
            is UiState.Success -> {
                item { Text("Playlist", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) }
                if (current.data.playlists.isEmpty()) {
                    item { EmptyMessage("Belum ada playlist", "Playlist yang kamu buat akan tampil di sini.") }
                } else {
                    items(current.data.playlists, key = { it.id }) { playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            onOpen = { viewModel.openPlaylist(playlist) },
                            onDelete = { viewModel.deletePlaylist(playlist.id) },
                        )
                    }
                }
                item { Text("Favorit", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) }
                if (current.data.favoriteSongs.isEmpty()) {
                    item { EmptyMessage("Belum ada lagu favorit", "Lagu yang kamu favoritkan akan tersimpan di sini.") }
                } else {
                    items(current.data.favoriteSongs, key = { "favorite-${it.id}" }) { song ->
                        SongRow(song, onPlay = { playbackViewModel.play(song) }) {
                            TextButton(onClick = { viewModel.setFavorite(song.id, false) }) { Text("Hapus") }
                            TextButton(
                                onClick = { songToAdd = song },
                                enabled = current.data.playlists.isNotEmpty(),
                            ) { Text("Ke playlist") }
                        }
                    }
                }
                item { Text("Baru diputar", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) }
                if (current.data.recentlyPlayedSongs.isEmpty()) {
                    item { EmptyMessage("Belum ada riwayat", "Lagu yang memenuhi aturan pencatatan akan tampil di sini.") }
                } else {
                    items(current.data.recentlyPlayedSongs, key = { "history-${it.id}" }) { song ->
                        SongRow(song, onPlay = { playbackViewModel.play(song) })
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false; playlistName = "" },
            title = { Text("Playlist baru") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Nama playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.createPlaylist(playlistName); showCreate = false; playlistName = "" },
                    enabled = playlistName.isNotBlank(),
                ) { Text("Buat") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; playlistName = "" }) { Text("Batal") } },
        )
    }

    songToAdd?.let { song ->
        AlertDialog(
            onDismissRequest = { songToAdd = null },
            title = { Text("Tambahkan ke playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    library?.playlists.orEmpty().forEach { playlist ->
                        OutlinedButton(
                            onClick = { viewModel.addSongToPlaylist(playlist.id, song.id); songToAdd = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(playlist.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { songToAdd = null }) { Text("Tutup") } },
        )
    }

    when (val selected = playlistState) {
        UiState.Empty -> Unit
        UiState.Loading -> AlertDialog(
            onDismissRequest = viewModel::closePlaylist,
            title = { Text("Memuat playlist") },
            text = { LoadingMessage("Memuat lagu…") },
            confirmButton = { TextButton(onClick = viewModel::closePlaylist) { Text("Tutup") } },
        )
        is UiState.Error -> AlertDialog(
            onDismissRequest = viewModel::closePlaylist,
            title = { Text("Playlist belum bisa dibuka") },
            text = { Text(selected.message) },
            confirmButton = { TextButton(onClick = viewModel::closePlaylist) { Text("Tutup") } },
        )
        is UiState.Success -> PlaylistDialog(selected.data, viewModel, playbackViewModel)
    }
}

@Composable
private fun PlaylistRow(playlist: PlaylistDto, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(playlist.name, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            playlist.description?.takeIf(String::isNotBlank)?.let { Text(it) }
        }
        TextButton(onClick = onOpen) { Text("Buka") }
        TextButton(onClick = onDelete) { Text("Hapus") }
    }
}

@Composable
private fun PlaylistDialog(contents: PlaylistContents, viewModel: CatalogViewModel, playbackViewModel: PlaybackViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::closePlaylist,
        title = { Text(contents.playlist.name) },
        text = {
            if (contents.songs.isEmpty()) {
                Text("Playlist ini belum memiliki lagu.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    contents.songs.forEach { song ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(song.title, modifier = Modifier.weight(1f))
                            TextButton(onClick = { playbackViewModel.play(song) }) { Text("Putar") }
                            TextButton(onClick = { viewModel.removeSongFromPlaylist(contents.playlist.id, song.id) }) { Text("Hapus") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::closePlaylist) { Text("Selesai") } },
    )
}
