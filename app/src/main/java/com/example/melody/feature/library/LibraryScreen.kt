package com.example.melody.feature.library

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import coil.compose.AsyncImage
import java.io.File

@Composable
fun LibraryScreen(
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    onOpenDetail: (String, String) -> Unit = { _, _ -> },
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLibrary()
    }
    val state by viewModel.library.collectAsStateWithLifecycle()
    val playlistState by viewModel.playlistContents.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var playlistName by rememberSaveable { mutableStateOf("") }
    var playlistToRename by remember { mutableStateOf<PlaylistDto?>(null) }
    var songToAdd by rememberSaveable { mutableStateOf<SongDto?>(null) }
    var pendingCoverPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val library = (state as? UiState.Success)?.data
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val playlistId = pendingCoverPlaylistId
        pendingCoverPlaylistId = null
        when (val result = playlistCoverPickerResult(uri)) {
            PlaylistCoverPickerResult.Cancelled -> Unit
            is PlaylistCoverPickerResult.Selected -> if (playlistId != null) {
                viewModel.setPlaylistCover(playlistId, result.uri, context.contentResolver)
            }
        }
    }
    val coverUpdate by viewModel.playlistCoverUpdate.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScreenHeading("Koleksi kamu", "Playlist dan lagu favoritmu, tersimpan di akunmu.")
                when (val update = coverUpdate) {
                    UiState.Loading -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text("Menyimpan cover playlist…")
                    }
                    is UiState.Error -> Text(update.message, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                    is UiState.Success -> Text("Cover playlist tersimpan di perangkat ini.")
                    UiState.Empty -> Unit
                }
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
                            onRename = { playlistToRename = playlist },
                            onDelete = { viewModel.deletePlaylist(playlist.id) },
                            onChooseCover = {
                                viewModel.clearPlaylistCoverUpdate()
                                pendingCoverPlaylistId = playlist.id
                                picker.launch("image/*")
                            },
                            coverFile = viewModel.localPlaylistCover(playlist.coverPath),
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
                            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
                            TextButton(
                                onClick = { songToAdd = song },
                                enabled = current.data.playlists.isNotEmpty(),
                            ) { Text("Ke playlist") }
                            TextButton(onClick = { onOpenDetail("song", song.id) }) { Text("Detail") }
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

    playlistToRename?.let { playlist ->
        var editedName by rememberSaveable(playlist.id) { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { playlistToRename = null },
            title = { Text("Ubah nama playlist") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Nama playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePlaylist(playlist.id, editedName)
                        playlistToRename = null
                    },
                    enabled = editedName.isNotBlank(),
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { playlistToRename = null }) { Text("Batal") } },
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
        is UiState.Success -> PlaylistDialog(selected.data, viewModel, playbackViewModel, onOpenDetail)
    }
}

@Composable
private fun PlaylistRow(
    playlist: PlaylistDto,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onChooseCover: () -> Unit,
    coverFile: File?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            coverFile?.let { AsyncImage(model = it, contentDescription = "Sampul ${playlist.name}") }
            if (playlist.coverPath != null && coverFile == null) {
                Text("Sampul lokal tidak ditemukan di perangkat ini.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
            Text(playlist.name, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            playlist.description?.takeIf(String::isNotBlank)?.let { Text(it) }
        }
        TextButton(onClick = onChooseCover) { Text("Sampul") }
        TextButton(onClick = onRename) { Text("Ubah nama") }
        TextButton(onClick = onOpen) { Text("Buka") }
        TextButton(onClick = onDelete) { Text("Hapus") }
    }
}

internal sealed interface PlaylistCoverPickerResult<out T> {
    data object Cancelled : PlaylistCoverPickerResult<Nothing>
    data class Selected<T>(val uri: T) : PlaylistCoverPickerResult<T>
}

internal fun <T : Any> playlistCoverPickerResult(uri: T?): PlaylistCoverPickerResult<T> =
    if (uri == null) PlaylistCoverPickerResult.Cancelled else PlaylistCoverPickerResult.Selected(uri)

@Composable
private fun PlaylistDialog(
    contents: PlaylistContents,
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    onOpenDetail: (String, String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = viewModel::closePlaylist,
        title = { Text(contents.playlist.name) },
        text = {
            if (contents.songs.isEmpty()) {
                Text("Playlist ini belum memiliki lagu.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { playbackViewModel.playQueue(contents.songs) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Putar playlist")
                    }
                    contents.songs.forEach { song ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(song.title, modifier = Modifier.weight(1f))
                            TextButton(onClick = { playbackViewModel.play(song) }) { Text("Putar") }
                            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
                            TextButton(onClick = { onOpenDetail("song", song.id) }) { Text("Detail") }
                            TextButton(onClick = { viewModel.removeSongFromPlaylist(contents.playlist.id, song.id) }) { Text("Hapus") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::closePlaylist) { Text("Selesai") } },
    )
}
