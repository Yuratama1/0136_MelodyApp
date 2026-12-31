package com.example.melody.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@HiltViewModel
class PlaybackViewModel @Inject constructor(
    private val manager: PlaybackManager,
    sessionManager: AuthSessionManager,
) : ViewModel() {
    val state: StateFlow<PlaybackUiState> = manager.state

    init {
        viewModelScope.launch {
            sessionManager.authState.collectLatest { auth ->
                if (auth !is AuthState.Authenticated) manager.stop()
            }
        }
    }

    fun play(song: SongDto) = manager.play(song)
    fun toggle() = manager.toggle()
    fun stop() = manager.stop()
    fun retryHistory() = manager.retryHistory()

    override fun onCleared() {
        manager.release()
    }
}
