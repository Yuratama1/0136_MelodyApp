package com.example.melody.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogSnapshot
import com.example.melody.data.repository.catalog.LibrarySnapshot
import com.example.melody.feature.catalog.CatalogArtwork
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.EmptyMessage
import com.example.melody.feature.catalog.ErrorMessage
import com.example.melody.feature.catalog.LoadingMessage
import com.example.melody.feature.catalog.ScreenHeading
import com.example.melody.feature.catalog.SongRow
import com.example.melody.feature.player.PlaybackViewModel

@Composable
fun HomeScreen(
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    onOpenDetail: (String, String) -> Unit = { _, _ -> },
    onOpenSearch: () -> Unit = {},
) {
    val state by viewModel.home.collectAsStateWithLifecycle()
    val libraryState by viewModel.library.collectAsStateWithLifecycle()
    val profileState by viewModel.profile.collectAsStateWithLifecycle()
    val greeting = (profileState as? UiState.Success)?.data?.displayName?.let { "Hai, $it" } ?: "Hai, musik lover"
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("MELODY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    ScreenHeading(greeting, "Musik dan koleksi pilihanmu, dalam satu tempat.")
                    OutlinedButton(onClick = onOpenSearch, modifier = Modifier.fillMaxWidth()) {
                        Text("Cari lagu, artis, atau album")
                    }
                    TextButton(onClick = viewModel::refreshHome) { Text("Muat ulang katalog") }
                }
            }
        }
        when (val current = state) {
            UiState.Loading -> item { LoadingMessage() }
            UiState.Empty -> item { EmptyMessage("Katalog masih kosong", "Lagu dan koleksi akan muncul di sini setelah tersedia di backend.") }
            is UiState.Error -> item { ErrorMessage(current.message, viewModel::refreshHome) }
            is UiState.Success -> catalogContent(
                current.data,
                (libraryState as? UiState.Success<LibrarySnapshot>)?.data,
                viewModel,
                playbackViewModel,
                onOpenDetail,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.catalogContent(
    snapshot: CatalogSnapshot,
    library: LibrarySnapshot?,
    viewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    onOpenDetail: (String, String) -> Unit,
) {
    item { SectionHeading("Baru diputar", "Riwayat yang memenuhi aturan pencatatan.") }
    val recent = library?.recentlyPlayedSongs.orEmpty().take(5)
    if (recent.isEmpty()) item { EmptyMessage("Belum ada riwayat", "Lagu yang memenuhi aturan riwayat akan tampil di sini.") }
    else items(recent, key = { "recent-${it.id}" }) { song ->
        SongRow(song, onPlay = { playbackViewModel.play(song) }) {
            TextButton(onClick = { onOpenDetail("song", song.id) }) { Text("Detail") }
        }
    }

    item { SectionHeading("Lagu di katalog", "Putar langsung atau buka detail lagu.") }
    if (snapshot.songs.isEmpty()) item { EmptyMessage("Belum ada lagu", "Katalog belum memiliki lagu untuk ditampilkan.") }
    else items(snapshot.songs.take(8), key = { "featured-${it.id}" }) { song ->
        SongRow(song, onPlay = { playbackViewModel.play(song) }) {
            TextButton(onClick = { viewModel.setFavorite(song.id, true) }) { Text("♡") }
            TextButton(onClick = { playbackViewModel.addToQueue(song) }) { Text("Queue +") }
            TextButton(onClick = { onOpenDetail("song", song.id) }) { Text("Detail") }
        }
    }

    item { SectionHeading("Album", "Jelajahi rilisan dalam katalog.") }
    val popularAlbums = snapshot.albums.sortedWith(
        compareByDescending<com.example.melody.data.remote.catalog.dto.AlbumDto> { album -> snapshot.songs.count { it.albumId == album.id } }
            .thenBy { it.title.lowercase() },
    ).take(6)
    if (popularAlbums.isEmpty()) item { Text("Belum ada album di katalog.") }
    else item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(popularAlbums, key = { "popular-album-${it.id}" }) { album ->
                Card(
                    onClick = { onOpenDetail("album", album.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillParentMaxWidth(0.78f),
                ) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CatalogArtwork("artwork", album.id, viewModel, "Sampul ${album.title}")
                        Column {
                            Text(album.title, style = MaterialTheme.typography.titleSmall)
                            Text("Album", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    item { SectionHeading("Artis", "Temukan katalog berdasarkan artis.") }
    val popularArtists = snapshot.artists.sortedWith(
        compareByDescending<com.example.melody.data.remote.catalog.dto.ArtistDto> { artist -> snapshot.songs.count { it.artistId == artist.id } }
            .thenBy { it.name.lowercase() },
    ).take(6)
    if (popularArtists.isEmpty()) item { Text("Belum ada artis di katalog.") }
    else items(popularArtists, key = { "popular-artist-${it.id}" }) { artist ->
        Card(
            onClick = { onOpenDetail("artist", artist.id) },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CatalogArtwork("artist", artist.id, viewModel, "Gambar ${artist.name}")
                Text(artist.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }

    item { SectionHeading("Genre", "Pilih genre untuk melihat lagu terkait.") }
    if (snapshot.genres.isEmpty()) item { Text("Belum ada genre di katalog.") }
    else items(snapshot.genres, key = { "genre-${it.id}" }) { genre ->
        Card(
            onClick = { onOpenDetail("genre", genre.id) },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(genre.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
