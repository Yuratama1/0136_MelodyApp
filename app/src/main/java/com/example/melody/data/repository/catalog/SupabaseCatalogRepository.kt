package com.example.melody.data.repository.catalog

import com.example.melody.core.config.SupabaseConfig
import com.example.melody.data.remote.catalog.SupabaseCatalogApi
import com.example.melody.data.remote.catalog.dto.PlaylistDto
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.remote.catalog.dto.UpsertFavoriteDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistDto
import com.example.melody.data.remote.catalog.dto.UpdatePlaylistDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistSongDto
import com.example.melody.data.remote.catalog.dto.UpdatePlaylistCoverDto
import com.example.melody.data.remote.catalog.dto.UpsertGenreDto
import com.example.melody.data.remote.catalog.dto.UpsertArtistDto
import com.example.melody.data.remote.catalog.dto.UpsertAlbumDto
import com.example.melody.data.remote.catalog.dto.UpsertSongDto
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.feature.auth.DisplayNameValidator
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

class SupabaseCatalogRepository @Inject constructor(
    private val api: SupabaseCatalogApi,
    private val sessionManager: AuthSessionManager,
    private val config: SupabaseConfig,
) : CatalogRepository {
    private suspend fun <T> pages(fetch: suspend (Int) -> List<T>): List<T> {
        val rows = mutableListOf<T>()
        do {
            val page = fetch(rows.size)
            rows.addAll(page)
        } while (page.size == SupabaseCatalogApi.DEFAULT_PAGE_SIZE)
        return rows
    }

    override suspend fun loadCatalog(): CatalogSnapshot = withAuthorization { authorization ->
        CatalogSnapshot(
            songs = pages { api.songs(authorization, order = "id.asc", offset = it) },
            artists = pages { api.artists(authorization, order = "id.asc", offset = it) },
            albums = pages { api.albums(authorization, order = "id.asc", offset = it) },
            genres = pages { api.genres(authorization, order = "id.asc", offset = it) },
        )
    }

    override suspend fun search(query: String): CatalogSearchResults {
        val normalized = query.trim()
        require(normalized.isNotEmpty()) { "Masukkan kata kunci pencarian." }
        return withAuthorization { authorization ->
            val filter = containsFilter(normalized)
            CatalogSearchResults(
                songs = api.songs(authorization, titleFilter = filter),
                artists = api.artists(authorization, nameFilter = filter),
                albums = api.albums(authorization, titleFilter = filter),
            )
        }
    }

    override suspend fun loadDetail(kind: String, id: String): CatalogDetail = withAuthorization { authorization ->
        require(id.isNotBlank()) { "ID katalog tidak valid." }
        when (kind.lowercase()) {
            "song" -> {
                val song = api.songs(authorization, idFilter = eqFilter(id)).singleOrNull()
                    ?: throw CatalogOperationException("Lagu tidak ditemukan.")
                val artist = api.artists(authorization, idFilter = eqFilter(song.artistId)).singleOrNull()
                val album = song.albumId?.let { api.albums(authorization, idFilter = eqFilter(it)).singleOrNull() }
                val genre = song.genreId?.let { api.genres(authorization, idFilter = eqFilter(it)).singleOrNull() }
                CatalogDetail.Song(song, artist, album, genre)
            }
            "artist" -> {
                val artist = api.artists(authorization, idFilter = eqFilter(id)).singleOrNull()
                    ?: throw CatalogOperationException("Artis tidak ditemukan.")
                val albums = api.albums(authorization, artistIdFilter = eqFilter(id))
                val songs = api.songs(authorization, artistIdFilter = eqFilter(id))
                CatalogDetail.Artist(artist, albums, songs)
            }
            "album" -> {
                val album = api.albums(authorization, idFilter = eqFilter(id)).singleOrNull()
                    ?: throw CatalogOperationException("Album tidak ditemukan.")
                val artist = api.artists(authorization, idFilter = eqFilter(album.artistId)).singleOrNull()
                val songs = api.songs(authorization, albumIdFilter = eqFilter(id))
                CatalogDetail.Album(album, artist, songs)
            }
            "genre" -> {
                val genre = api.genres(authorization, idFilter = eqFilter(id)).singleOrNull()
                    ?: throw CatalogOperationException("Genre tidak ditemukan.")
                val songs = api.songs(authorization, genreIdFilter = eqFilter(id))
                CatalogDetail.Genre(genre, songs)
            }
            else -> throw IllegalArgumentException("Jenis detail katalog tidak valid.")
        }
    }

    override suspend fun loadLibrary(): LibrarySnapshot = withAuthorization { authorization ->
        val playlists = api.playlists(authorization)
        val favoriteIds = api.favorites(authorization).map { it.songId }.distinct()
        val favoriteSongs = favoriteIds.takeIf(List<String>::isNotEmpty)?.let { ids ->
            api.songs(authorization, idFilter = inFilter(ids), order = "title.asc", limit = ids.size)
        }.orEmpty()
        val historyIds = api.playHistory(authorization).map { it.songId }.distinct()
        val historySongs = historyIds.takeIf { it.isNotEmpty() }?.let { ids ->
            api.songs(authorization, idFilter = inFilter(ids), order = "title.asc", limit = ids.size)
                .associateBy(SongDto::id)
        }.orEmpty()
        val recentlyPlayed = historyIds.mapNotNull(historySongs::get)
        LibrarySnapshot(
            playlists = playlists,
            favoriteSongs = favoriteSongs,
            recentlyPlayedSongs = recentlyPlayed,
        )
    }

    override suspend fun loadProfile(userId: String): ProfileDto = withAuthorization { authorization ->
        api.profile(authorization, idFilter = eqFilter(userId)).singleOrNull()
            ?: throw ProfileUnavailableException()
    }

    override suspend fun updateDisplayName(userId: String, displayName: String): ProfileDto {
        val trimmed = displayName.trim()
        val validationError = DisplayNameValidator.validate(trimmed)
        require(validationError == null) { validationError ?: "Nama tampilan tidak valid." }
        return withAuthorization { authorization ->
            api.updateProfile(
                authorization = authorization,
                idFilter = eqFilter(userId),
                body = mapOf("display_name" to trimmed),
            ).singleOrNull() ?: throw ProfileUnavailableException()
        }
    }

    override suspend fun createPlaylist(userId: String, name: String): PlaylistDto {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Nama playlist wajib diisi." }
        return withAuthorization { authorization ->
            api.createPlaylist(authorization, body = UpsertPlaylistDto(userId, trimmed))
                .singleOrNull() ?: throw CatalogOperationException("Playlist tidak dapat dibuat.")
        }
    }

    override suspend fun updatePlaylist(playlistId: String, name: String): PlaylistDto {
        val trimmed = name.trim()
        require(playlistId.isNotBlank() && trimmed.isNotEmpty()) { "Nama playlist wajib diisi." }
        return withAuthorization { authorization ->
            api.updatePlaylist(
                authorization = authorization,
                idFilter = eqFilter(playlistId),
                body = UpdatePlaylistDto(trimmed),
            ).singleOrNull() ?: throw CatalogOperationException("Playlist tidak dapat diperbarui.")
        }
    }

    override suspend fun updatePlaylistCover(playlistId: String, localPath: String): PlaylistDto =
        withAuthorization { authorization ->
            api.updatePlaylistCover(
                authorization = authorization,
                idFilter = eqFilter(playlistId),
                body = UpdatePlaylistCoverDto(localPath),
            ).singleOrNull() ?: throw CatalogOperationException("Cover playlist tidak dapat disimpan.")
        }

    override suspend fun deletePlaylist(playlistId: String) = withAuthorization { authorization ->
        api.deletePlaylist(authorization, idFilter = eqFilter(playlistId))
    }

    override suspend fun loadPlaylist(playlist: PlaylistDto): PlaylistContents = withAuthorization { authorization ->
        val rows = api.playlistSongs(authorization, playlistIdFilter = eqFilter(playlist.id))
        val songIds = rows.map { it.songId }.distinct()
        val songsById = songIds.takeIf { it.isNotEmpty() }?.let { ids ->
            api.songs(authorization, idFilter = inFilter(ids), order = "title.asc", limit = ids.size)
                .associateBy(SongDto::id)
        }.orEmpty()
        PlaylistContents(playlist, rows.mapNotNull { songsById[it.songId] })
    }

    override suspend fun addSongToPlaylist(playlistId: String, songId: String) = withAuthorization { authorization ->
        val rows = api.playlistSongs(authorization, playlistIdFilter = eqFilter(playlistId))
        val nextPosition = (rows.maxOfOrNull { it.position } ?: 0) + 1
        api.addPlaylistSong(
            authorization,
            body = UpsertPlaylistSongDto(playlistId, songId, nextPosition),
        )
    }

    override suspend fun removeSongFromPlaylist(playlistId: String, songId: String) = withAuthorization { authorization ->
        api.removePlaylistSong(
            authorization,
            playlistIdFilter = eqFilter(playlistId),
            songIdFilter = eqFilter(songId),
        )
    }

    override suspend fun setFavorite(userId: String, songId: String, favorite: Boolean) =
        withAuthorization { authorization ->
            if (favorite) {
                api.addFavorite(authorization, body = UpsertFavoriteDto(userId, songId))
            } else {
                api.removeFavorite(authorization, songIdFilter = eqFilter(songId))
            }
        }

    override suspend fun saveGenre(id: String?, name: String, description: String?): Unit = withAuthorization { auth ->
        require(name.isNotBlank()); val body = UpsertGenreDto(name.trim(), description?.trim()?.ifBlank { null })
        val rows = if (id == null) {
            api.createGenre(auth, body)
        } else {
            api.updateGenre(auth, idFilter = eqFilter(id), body = body)
        }
        val saved = rows.single().id
        check(saved.isNotBlank() && (id == null || saved == id))
    }
    override suspend fun saveArtist(id: String?, name: String, bio: String?, imagePath: String?): Unit = withAuthorization { auth ->
        require(name.isNotBlank()); val body = UpsertArtistDto(name.trim(), bio?.trim()?.ifBlank { null })
        val rows = if (id == null) {
            api.createArtist(auth, body)
        } else {
            api.updateArtist(auth, idFilter = eqFilter(id), body = body)
        }
        val saved = rows.single().id
        check(saved.isNotBlank() && (id == null || saved == id))
    }
    override suspend fun saveAlbum(id: String?, title: String, artistId: String, year: Int?, coverPath: String?): Unit = withAuthorization { auth ->
        require(title.isNotBlank() && artistId.isNotBlank()); val body = UpsertAlbumDto(title.trim(), artistId, year)
        val rows = if (id == null) {
            api.createAlbum(auth, body)
        } else {
            api.updateAlbum(auth, idFilter = eqFilter(id), body = body)
        }
        val saved = rows.single().id
        check(saved.isNotBlank() && (id == null || saved == id))
    }
    override suspend fun saveSong(id: String?, title: String, artistId: String, albumId: String?, genreId: String?, duration: Int, audioPath: String, externalId: String?): Unit = withAuthorization { auth ->
        require(title.isNotBlank() && artistId.isNotBlank() && duration > 0 && audioPath.isNotBlank())
        val normalizedExternalId = externalId?.trim()?.ifBlank { null }
        if (normalizedExternalId != null) {
            val duplicate = api.songs(auth, limit = 2, externalIdFilter = eqFilter(normalizedExternalId))
                .any { it.id != id }
            require(!duplicate) { "External ID sudah digunakan oleh lagu lain." }
        }
        val body = UpsertSongDto(title.trim(), artistId, albumId?.ifBlank { null }, genreId?.ifBlank { null }, duration, normalizedExternalId)
        requireNotNull(id)
        check(api.updateSong(auth, idFilter = eqFilter(id), body = body).singleOrNull()?.id == id)
    }
    override suspend fun deleteCatalog(kind: String, id: String) = withAuthorization { auth ->
        require(id.isNotBlank())
        val rows = when (kind) { "genre" -> api.deleteGenre(auth, eqFilter(id)); "artist" -> api.deleteArtist(auth, eqFilter(id)); "album" -> api.deleteAlbum(auth, eqFilter(id)); "song" -> api.deleteSong(auth, eqFilter(id)); else -> error("Jenis katalog tidak valid.") }
        check(rows.size == 1)
    }

    private suspend fun <T> withAuthorization(block: suspend (String) -> T): T {
        if (!config.isConfigured) throw CatalogUnavailableException()
        val accessToken = sessionManager.getValidAccessToken()
            ?: throw CatalogAuthenticationRequiredException()
        return try {
            block("Bearer $accessToken")
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val refreshedToken = sessionManager.refreshAccessToken()
                ?: throw CatalogAuthenticationRequiredException()
            block("Bearer $refreshedToken")
        }
    }

    private fun eqFilter(value: String): String = "eq.${escapePostgrest(value)}"

    private fun inFilter(values: List<String>): String = "in.(${values.joinToString(",") { escapePostgrest(it) }})"

    private fun containsFilter(value: String): String = "ilike.*${escapePostgrest(value)}*"

    /** Escape filter punctuation and wildcard characters before Retrofit URL-encodes the query value. */
    private fun escapePostgrest(value: String): String = buildString(value.length) {
        value.forEach { char ->
            if (char in POSTGREST_FILTER_SPECIALS) append('\\')
            append(char)
        }
    }

    private companion object {
        val POSTGREST_FILTER_SPECIALS = setOf('\\', '%', '_', '*', ',', '(', ')', '"')
    }
}

class CatalogUnavailableException : IllegalStateException("Backend belum dikonfigurasi pada perangkat ini.")
class CatalogAuthenticationRequiredException : IllegalStateException("Sesi login tidak tersedia. Silakan login kembali.")
class ProfileUnavailableException : IllegalStateException("Profil pengguna belum tersedia.")
class CatalogOperationException(message: String) : IllegalStateException(message)
