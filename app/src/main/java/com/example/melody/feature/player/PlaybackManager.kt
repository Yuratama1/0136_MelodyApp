package com.example.melody.feature.player

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.repository.playback.PlaybackRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaybackUiState(
    val song: SongDto? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val message: String? = null,
    val historyMessage: String? = null,
    val historyRetryAvailable: Boolean = false,
)

@Singleton
class PlaybackManager @Inject constructor(
    @ApplicationContext context: Context,
    private val repository: PlaybackRepository,
) {
    private val player = ExoPlayer.Builder(context).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()
    private var song: SongDto? = null
    private var sessionId: String? = null
    private var tracker: PlaybackThresholdTracker? = null
    private var recorded = false
    private var renewingUrl = false
    private var renewalGate = SignedUrlRenewalGate()
    private var monitor: Job? = null
    private var recordJob: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                tracker?.setPlaying(isPlaying)
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = player.duration.takeIf { it > 0 } ?: song?.duration?.toLong() ?: 0L,
                )
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                tracker?.onSeek()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (renewingUrl || song == null || !renewalGate.beginRenewal()) {
                    _state.value = _state.value.copy(message = "Audio tidak dapat diputar. Coba putar ulang.")
                } else {
                    renewExpiredUrl()
                }
            }
        })
        monitor = scope.launch {
            while (isActive) {
                val currentSong = song
                val currentSession = sessionId
                val currentTracker = tracker
                if (currentSong != null && currentSession != null && currentTracker != null) {
                    val now = SystemClock.elapsedRealtime()
                    if (currentTracker.sample(player.currentPosition, now) && !recorded) {
                        recorded = true
                        recordJob = launch {
                            try {
                                repository.record(currentSong.id, currentSession)
                                _state.value = _state.value.copy(historyMessage = null)
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                _state.value = _state.value.copy(
                                    historyMessage = "Riwayat belum tersimpan.",
                                    historyRetryAvailable = true,
                                )
                            }
                        }
                    }
                    _state.value = _state.value.copy(positionMs = player.currentPosition.coerceAtLeast(0L))
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun play(song: SongDto) {
        scope.launch {
            this@PlaybackManager.song = song
            sessionId = UUID.randomUUID().toString()
            tracker = PlaybackThresholdTracker(song.duration.toLong())
            recorded = false
            renewalGate = SignedUrlRenewalGate()
            renewingUrl = false
            recordJob?.cancel()
            _state.value = PlaybackUiState(song = song, isBuffering = true, durationMs = song.duration.toLong())
            try {
                val response = repository.audioUrl(song.id)
                if (response.expiresIn != 1800 || !response.url.startsWith("https://")) {
                    error("Backend mengembalikan signed URL yang tidak valid.")
                }
                player.setMediaItem(MediaItem.fromUri(response.url))
                player.prepare()
                player.playWhenReady = true
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _state.value = _state.value.copy(isBuffering = false, message = "Audio belum tersedia. Periksa koneksi lalu coba lagi.")
            }
        }
    }

    fun toggle() {
        if (player.isPlaying) {
            player.pause()
        } else if (song != null) {
            if (player.playbackState == Player.STATE_ENDED) {
                sessionId = UUID.randomUUID().toString()
                tracker = PlaybackThresholdTracker(song!!.duration.toLong())
                recorded = false
                renewalGate = SignedUrlRenewalGate()
                player.seekTo(0)
            }
            player.play()
        }
    }

    fun retryHistory() {
        val currentSong = song ?: return
        val currentSession = sessionId ?: return
        if (!_state.value.historyRetryAvailable || recordJob?.isActive == true) return
        _state.value = _state.value.copy(historyMessage = null, historyRetryAvailable = false)
        recordJob = scope.launch {
            try {
                repository.record(currentSong.id, currentSession)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    historyMessage = "Riwayat belum tersimpan.",
                    historyRetryAvailable = true,
                )
            }
        }
    }

    fun stop() {
        player.stop()
        player.clearMediaItems()
        song = null
        sessionId = null
        tracker = null
        recorded = false
        renewalGate = SignedUrlRenewalGate()
        recordJob?.cancel()
        _state.value = PlaybackUiState()
    }

    fun release() {
        monitor?.cancel()
        player.release()
        scope.coroutineContext[Job]?.cancel()
    }

    private fun renewExpiredUrl() {
        val currentSong = song ?: return
        renewingUrl = true
        val resumeAt = player.currentPosition.coerceAtLeast(0L)
        scope.launch {
            try {
                val response = repository.audioUrl(currentSong.id)
                require(response.expiresIn == 1800 && response.url.startsWith("https://"))
                player.setMediaItem(MediaItem.fromUri(response.url), resumeAt)
                player.prepare()
                player.playWhenReady = true
                _state.value = _state.value.copy(message = null)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _state.value = _state.value.copy(isBuffering = false, message = "Tautan audio kedaluwarsa dan belum dapat diperbarui.")
            } finally {
                renewingUrl = false
            }
        }
    }

    private companion object { const val POLL_INTERVAL_MS = 250L }
}
