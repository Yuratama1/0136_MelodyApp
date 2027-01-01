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
    val queue: List<SongDto> = emptyList(),
    val currentQueueIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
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
    private var trackLoadJob: Job? = null
    private var urlRenewalJob: Job? = null
    private var queue = PlaybackQueue()
    private val failedQueueEntries = mutableSetOf<Int>()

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
                if (playbackState == Player.STATE_ENDED && queue.repeatMode != RepeatMode.ONE) {
                    advanceAfterEnd()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                tracker?.onSeek()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (song == null || renewingUrl) return
                if (renewalGate.beginRenewal()) renewExpiredUrl() else skipAfterFailure()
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

    fun play(song: SongDto) = playQueue(listOf(song))

    fun playQueue(snapshot: List<SongDto>, selectedIndex: Int = 0) {
        if (snapshot.isEmpty()) return
        trackLoadJob?.cancel()
        urlRenewalJob?.cancel()
        trackLoadJob = scope.launch {
            queue = PlaybackQueue().start(snapshot, selectedIndex)
            failedQueueEntries.clear()
            player.repeatMode = Player.REPEAT_MODE_OFF
            publishQueue()
            startCurrentTrack()
        }
    }

    fun addToQueue(song: SongDto) {
        if (queue.current == null) {
            play(song)
            return
        }
        queue = queue.add(song)
        publishQueue()
    }

    fun next() {
        val nextQueue = queue.next() ?: return
        failedQueueEntries.clear()
        queue = nextQueue
        publishQueue()
        requestCurrentTrack()
    }

    fun previous() {
        val previousQueue = queue.previous(player.currentPosition) ?: return
        if (previousQueue.currentIndex == queue.currentIndex) {
            player.seekTo(0)
            _state.value = _state.value.copy(positionMs = 0)
            return
        }
        queue = previousQueue
        failedQueueEntries.clear()
        publishQueue()
        requestCurrentTrack()
    }

    fun selectQueue(index: Int) {
        val selected = queue.select(index) ?: return
        failedQueueEntries.clear()
        queue = selected
        publishQueue()
        requestCurrentTrack()
    }

    fun removeUpcoming(index: Int) {
        queue = queue.removeUpcoming(index) ?: return
        publishQueue()
    }

    fun clearUpcoming() {
        queue = queue.clearUpcoming()
        publishQueue()
    }

    fun toggleShuffle() {
        queue = queue.withShuffle(!queue.shuffleEnabled)
        publishQueue()
    }

    fun cycleRepeat() {
        val next = when (queue.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.OFF
        }
        queue = queue.withRepeat(next)
        player.repeatMode = if (next == RepeatMode.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        publishQueue()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    private suspend fun startCurrentTrack() {
        val current = queue.current ?: return
        // Stop the previous media item before awaiting a fresh signed URL. Otherwise the
        // monitor can attribute the previous song's position to the new session.
        player.pause()
        player.stop()
        song = current
        sessionId = UUID.randomUUID().toString()
        tracker = PlaybackThresholdTracker(current.duration.toLong())
        recorded = false
        renewalGate = SignedUrlRenewalGate()
        renewingUrl = false
        recordJob?.cancel()
        _state.value = _state.value.copy(
            song = current,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0,
            durationMs = current.duration.toLong(),
            message = null,
            historyMessage = null,
            historyRetryAvailable = false,
        )
        try {
            val response = repository.audioUrl(current.id)
            require(response.expiresIn == 1800 && response.url.startsWith("https://")) {
                "Backend mengembalikan signed URL yang tidak valid."
            }
            player.setMediaItem(MediaItem.fromUri(response.url))
            player.prepare()
            player.playWhenReady = true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            skipAfterFailure()
        }
    }

    private fun publishQueue() {
        _state.value = _state.value.copy(
            queue = queue.songs,
            currentQueueIndex = queue.currentIndex,
            shuffleEnabled = queue.shuffleEnabled,
            repeatMode = queue.repeatMode,
        )
    }

    private fun requestCurrentTrack() {
        trackLoadJob?.cancel()
        urlRenewalJob?.cancel()
        renewingUrl = false
        trackLoadJob = scope.launch { startCurrentTrack() }
    }

    private fun advanceAfterEnd() {
        val nextQueue = queue.next()
        if (nextQueue == null) {
            _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
            return
        }
        queue = nextQueue
        publishQueue()
        requestCurrentTrack()
    }

    private fun skipAfterFailure() {
        failedQueueEntries += queue.currentIndex
        if (failedQueueEntries.size >= queue.songs.size.coerceAtLeast(1)) {
            _state.value = _state.value.copy(isPlaying = false, isBuffering = false, message = "Audio tidak dapat diputar.")
            return
        }
        val nextQueue = queue.next()
        if (nextQueue == null) {
            _state.value = _state.value.copy(isPlaying = false, isBuffering = false, message = "Audio tidak dapat diputar.")
            return
        }
        queue = nextQueue
        publishQueue()
        requestCurrentTrack()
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
        queue = PlaybackQueue()
        renewalGate = SignedUrlRenewalGate()
        recordJob?.cancel()
        trackLoadJob?.cancel()
        urlRenewalJob?.cancel()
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
        urlRenewalJob?.cancel()
        urlRenewalJob = scope.launch {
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
                skipAfterFailure()
            } finally {
                renewingUrl = false
            }
        }
    }

    private companion object { const val POLL_INTERVAL_MS = 250L }
}
