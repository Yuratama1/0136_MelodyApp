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
    fun playQueue(songs: List<SongDto>, selectedIndex: Int = 0) = manager.playQueue(songs, selectedIndex)
    fun addToQueue(song: SongDto) = manager.addToQueue(song)
    fun next() = manager.next()
    fun previous() = manager.previous()
    fun selectQueue(index: Int) = manager.selectQueue(index)
    fun removeUpcoming(index: Int) = manager.removeUpcoming(index)
    fun clearUpcoming() = manager.clearUpcoming()
    fun toggleShuffle() = manager.toggleShuffle()
    fun cycleRepeat() = manager.cycleRepeat()
    fun seekTo(positionMs: Long) = manager.seekTo(positionMs)
    fun toggle() = manager.toggle()
    fun stop() = manager.stop()
    fun retryCurrentTrack() = manager.retryCurrentTrack()
    fun retryHistory() = manager.retryHistory()

    override fun onCleared() {
        manager.release()
    }
}
