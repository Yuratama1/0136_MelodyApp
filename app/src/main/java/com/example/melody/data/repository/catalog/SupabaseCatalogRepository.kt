package com.example.melody.data.repository.catalog

import com.example.melody.core.config.SupabaseConfig
import com.example.melody.data.remote.catalog.SupabaseCatalogApi
import com.example.melody.data.remote.catalog.dto.PlaylistDto
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.remote.catalog.dto.UpsertFavoriteDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistSongDto
import com.example.melody.data.remote.catalog.dto.UpdatePlaylistCoverDto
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
    override suspend fun loadCatalog(): CatalogSnapshot = withAuthorization { authorization ->
        CatalogSnapshot(
            songs = api.songs(authorization),
            artists = api.artists(authorization),
            albums = api.albums(authorization),
            genres = api.genres(authorization),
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
