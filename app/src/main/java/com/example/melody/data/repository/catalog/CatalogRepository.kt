package com.example.melody.data.repository.catalog

import com.example.melody.data.remote.catalog.dto.AlbumDto
import com.example.melody.data.remote.catalog.dto.ArtistDto
import com.example.melody.data.remote.catalog.dto.GenreDto
import com.example.melody.data.remote.catalog.dto.PlaylistDto
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.remote.catalog.dto.*

data class CatalogSnapshot(
    val songs: List<SongDto>,
    val artists: List<ArtistDto>,
    val albums: List<AlbumDto>,
    val genres: List<GenreDto>,
)

data class CatalogSearchResults(
    val songs: List<SongDto>,
    val artists: List<ArtistDto>,
    val albums: List<AlbumDto>,
)

data class LibrarySnapshot(
    val playlists: List<PlaylistDto>,
    val favoriteSongs: List<SongDto>,
    val recentlyPlayedSongs: List<SongDto>,
)

data class PlaylistContents(val playlist: PlaylistDto, val songs: List<SongDto>)

sealed interface CatalogDetail {
    data class Song(val song: SongDto, val artist: ArtistDto?, val album: AlbumDto?, val genre: GenreDto?) : CatalogDetail
    data class Artist(val artist: ArtistDto, val albums: List<AlbumDto>, val songs: List<SongDto>) : CatalogDetail
    data class Album(val album: AlbumDto, val artist: ArtistDto?, val songs: List<SongDto>) : CatalogDetail
    data class Genre(val genre: GenreDto, val songs: List<SongDto>) : CatalogDetail
}

interface CatalogRepository {
    suspend fun loadCatalog(): CatalogSnapshot
    suspend fun search(query: String): CatalogSearchResults
    suspend fun loadDetail(kind: String, id: String): CatalogDetail = throw UnsupportedOperationException("Detail katalog belum tersedia.")
    suspend fun loadLibrary(): LibrarySnapshot
    suspend fun loadProfile(userId: String): ProfileDto
    suspend fun updateDisplayName(userId: String, displayName: String): ProfileDto
    suspend fun createPlaylist(userId: String, name: String): PlaylistDto
    suspend fun updatePlaylist(playlistId: String, name: String): PlaylistDto
    suspend fun updatePlaylistCover(playlistId: String, localPath: String): PlaylistDto
    suspend fun deletePlaylist(playlistId: String)
    suspend fun loadPlaylist(playlist: PlaylistDto): PlaylistContents
    suspend fun addSongToPlaylist(playlistId: String, songId: String)
    suspend fun removeSongFromPlaylist(playlistId: String, songId: String)
    suspend fun setFavorite(userId: String, songId: String, favorite: Boolean)
    suspend fun saveGenre(id: String?, name: String, description: String?)
    suspend fun saveArtist(id: String?, name: String, bio: String?, imagePath: String?)
    suspend fun saveAlbum(id: String?, title: String, artistId: String, year: Int?, coverPath: String?)
    suspend fun saveSong(id: String?, title: String, artistId: String, albumId: String?, genreId: String?, duration: Int, audioPath: String, externalId: String?)
    suspend fun deleteCatalog(kind: String, id: String)
}
