package com.example.melody.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.catalog.CatalogRepository
import com.example.melody.data.repository.catalog.CatalogSearchResults
import com.example.melody.data.repository.catalog.CatalogSnapshot
import com.example.melody.data.repository.catalog.LibrarySnapshot
import com.example.melody.data.repository.catalog.PlaylistContents
import com.example.melody.data.repository.catalog.ProfileUnavailableException
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import com.example.melody.data.repository.playback.PlaybackRepository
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

    suspend fun publicArtworkUrl(kind: String, catalogId: String): String =
        playbackRepository.publicArtworkUrl(kind, catalogId).url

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
        viewModelScope.launch {
            target.value = UiState.Loading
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
