package com.example.melody.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogRepository
import com.example.melody.data.repository.catalog.CatalogSearchResults
import com.example.melody.data.repository.catalog.CatalogDetail
import com.example.melody.data.repository.catalog.CatalogSnapshot
import com.example.melody.data.repository.catalog.LibrarySnapshot
import com.example.melody.data.repository.catalog.PlaylistContents
import com.example.melody.data.repository.catalog.ProfileUnavailableException
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import com.example.melody.data.repository.playback.PlaybackRepository
import com.example.melody.data.repository.catalog.PlaylistCoverStore
import android.content.ContentResolver
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val repositoryProvider: Provider<CatalogRepository>,
    private val sessionManager: AuthSessionManager,
    private val playbackRepository: PlaybackRepository,
    private val playlistCoverStore: PlaylistCoverStore,
) : ViewModel() {
    private val _home = MutableStateFlow<UiState<CatalogSnapshot>>(UiState.Empty)
    val home: StateFlow<UiState<CatalogSnapshot>> = _home.asStateFlow()

    private val _search = MutableStateFlow<UiState<CatalogSearchResults>>(UiState.Empty)
    val search: StateFlow<UiState<CatalogSearchResults>> = _search.asStateFlow()

    private val _library = MutableStateFlow<UiState<LibrarySnapshot>>(UiState.Empty)
    val library: StateFlow<UiState<LibrarySnapshot>> = _library.asStateFlow()

    private val _profile = MutableStateFlow<UiState<ProfileDto>>(UiState.Empty)
    val profile: StateFlow<UiState<ProfileDto>> = _profile.asStateFlow()

    private val _playlistContents = MutableStateFlow<UiState<PlaylistContents>>(UiState.Empty)
    val playlistContents: StateFlow<UiState<PlaylistContents>> = _playlistContents.asStateFlow()

    private val _detail = MutableStateFlow<UiState<CatalogDetail>>(UiState.Empty)
    val detail: StateFlow<UiState<CatalogDetail>> = _detail.asStateFlow()

    private val _playlistCoverUpdate = MutableStateFlow<UiState<String>>(UiState.Empty)
    val playlistCoverUpdate: StateFlow<UiState<String>> = _playlistCoverUpdate.asStateFlow()

    private var loadedUserId: String? = null

    init {
        viewModelScope.launch {
            sessionManager.authState.collectLatest { state ->
                val userId = (state as? AuthState.Authenticated)?.session?.userId
                if (userId == null) {
                    loadedUserId = null
                    _home.value = UiState.Empty
                    _search.value = UiState.Empty
                    _library.value = UiState.Empty
                    _profile.value = UiState.Empty
                } else if (loadedUserId != userId) {
                    loadedUserId = userId
                    refreshHome()
                    refreshLibrary()
                    refreshProfile(userId)
                }
            }
        }
    }

    fun refreshHome() = loadInto(_home) { repositoryProvider.get().loadCatalog() }

    suspend fun adminWrite(d: CatalogDraft, delete: Boolean = false) {
        val id = d.id
        val repo = repositoryProvider.get()
        if (delete) repo.deleteCatalog(d.kind, requireNotNull(id))
        else when(d.kind) {
            "genre" -> repo.saveGenre(id,d.label,d.notes)
            "artist" -> repo.saveArtist(id,d.label,d.notes,d.path)
            "album" -> repo.saveAlbum(id,d.label,d.artist!!,d.year.toIntOrNull(),d.path)
            "song" -> repo.saveSong(id,d.label,d.artist!!,d.album,d.genre,d.duration.toInt(),d.path!!,d.mbid)
        }
    }

    fun openDetail(kind: String, id: String) = loadInto(_detail) {
        repositoryProvider.get().loadDetail(kind, id)
    }

    fun closeDetail() { _detail.value = UiState.Empty }

    suspend fun publicArtworkUrl(kind: String, catalogId: String): String =
        playbackRepository.publicArtworkUrl(kind, catalogId).url

    fun localPlaylistCover(path: String?): File? = playlistCoverStore.existingLocalFile(path)

    fun setPlaylistCover(playlistId: String, uri: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            _playlistCoverUpdate.value = UiState.Loading
            try {
                val path = withContext(Dispatchers.IO) { playlistCoverStore.copySelectedCover(playlistId, uri, resolver) }
                repositoryProvider.get().updatePlaylistCover(playlistId, path)
                refreshLibrary()
                _playlistCoverUpdate.value = UiState.Success(path)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                val safeMessage = when ((exception as? retrofit2.HttpException)?.code()) {
                    401 -> "Sesi tidak berlaku. Login kembali lalu coba lagi."
                    403 -> "Playlist tidak dapat diperbarui oleh akun ini."
                    409 -> "Data playlist berubah. Muat ulang lalu coba lagi."
                    else -> exception.message?.takeIf { exception is IllegalArgumentException }
                        ?: "Cover belum dapat disimpan. File lokal tetap dipertahankan agar tidak menghapus data yang mungkin diperlukan."
                }
                _playlistCoverUpdate.value = UiState.Error(safeMessage, exception)
            }
        }
    }

    fun clearPlaylistCoverUpdate() { _playlistCoverUpdate.value = UiState.Empty }

    fun refreshLibrary() = loadInto(_library) { repositoryProvider.get().loadLibrary() }

    fun refreshProfile(userId: String? = loadedUserId) {
        if (userId == null) return
        loadInto(_profile) { repositoryProvider.get().loadProfile(userId) }
    }

    fun search(query: String) {
        if (query.isBlank()) {
            _search.value = UiState.Empty
            return
        }
        loadInto(_search) { repositoryProvider.get().search(query) }
    }

    fun createPlaylist(name: String, userId: String? = loadedUserId) {
        if (userId == null) return
        viewModelScope.launch {
            try {
                _library.value = UiState.Loading
                repositoryProvider.get().createPlaylist(userId, name)
                _library.value = UiState.Success(repositoryProvider.get().loadLibrary())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _library.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            try {
                repositoryProvider.get().deletePlaylist(playlistId)
                _library.value = UiState.Success(repositoryProvider.get().loadLibrary())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _library.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun updatePlaylist(playlistId: String, name: String) {
        viewModelScope.launch {
            try {
                val repository = repositoryProvider.get()
                val updated = repository.updatePlaylist(playlistId, name)
                _library.value = UiState.Success(repository.loadLibrary())
                val current = (_playlistContents.value as? UiState.Success)?.data
                if (current?.playlist?.id == playlistId) {
                    _playlistContents.value = UiState.Success(repository.loadPlaylist(updated))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _library.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun openPlaylist(playlist: com.example.melody.data.remote.catalog.dto.PlaylistDto) {
        loadInto(_playlistContents) { repositoryProvider.get().loadPlaylist(playlist) }
    }

    fun closePlaylist() { _playlistContents.value = UiState.Empty }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            try {
                repositoryProvider.get().addSongToPlaylist(playlistId, songId)
                val current = (_playlistContents.value as? UiState.Success)?.data
                if (current?.playlist?.id == playlistId) openPlaylist(current.playlist)
                _library.value = UiState.Success(repositoryProvider.get().loadLibrary())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _playlistContents.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            try {
                repositoryProvider.get().removeSongFromPlaylist(playlistId, songId)
                val current = (_playlistContents.value as? UiState.Success)?.data
                if (current?.playlist?.id == playlistId) openPlaylist(current.playlist)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _playlistContents.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun setFavorite(songId: String, isFavorite: Boolean, userId: String? = loadedUserId) {
        if (userId == null) return
        viewModelScope.launch {
            try {
                repositoryProvider.get().setFavorite(userId, songId, isFavorite)
                _library.value = UiState.Success(repositoryProvider.get().loadLibrary())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _library.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    fun updateDisplayName(displayName: String, userId: String? = loadedUserId) {
        if (userId == null) return
        viewModelScope.launch {
            try {
                _profile.value = UiState.Loading
                _profile.value = UiState.Success(repositoryProvider.get().updateDisplayName(userId, displayName))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _profile.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    private fun <T> loadInto(
        target: MutableStateFlow<UiState<T>>,
        load: suspend () -> T,
    ) {
        target.value = UiState.Loading
        viewModelScope.launch {
            try {
                val result = load()
                target.value = if (isEmptyResult(result)) UiState.Empty else UiState.Success(result)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                target.value = UiState.Error(exception.userMessage(), exception)
            }
        }
    }

    private fun isEmptyResult(value: Any?): Boolean = when (value) {
        is CatalogSnapshot -> value.songs.isEmpty() && value.artists.isEmpty() && value.albums.isEmpty() && value.genres.isEmpty()
        is CatalogSearchResults -> value.songs.isEmpty() && value.artists.isEmpty() && value.albums.isEmpty()
        is LibrarySnapshot -> value.playlists.isEmpty() && value.favoriteSongs.isEmpty() && value.recentlyPlayedSongs.isEmpty()
        else -> false
    }

    private fun Exception.userMessage(): String = when (this) {
        is ProfileUnavailableException -> message.orEmpty()
        else -> "Belum dapat memuat data. Periksa koneksi atau coba lagi."
    }
}
