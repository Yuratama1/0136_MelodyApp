package com.example.melody.feature.player

import android.content.Context
import android.os.SystemClock
import android.util.Log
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
) {
    val canAdvance: Boolean
        get() = currentQueueIndex >= 0 && (
            currentQueueIndex + 1 < queue.size || (repeatMode == RepeatMode.ALL && queue.isNotEmpty())
        )
}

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
    private var operationId: String = ""
    private var prepareStartedAt: Long? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                tracker?.setPlaying(isPlaying)
                _state.value = _state.value.copy(isPlaying = isPlaying)
                Log.i(TAG, "playback_stage=media3_isPlaying result=$isPlaying operation_id=$operationId")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = player.duration.takeIf { it > 0 } ?: song?.duration?.toLong() ?: 0L,
                )
                if (playbackState == Player.STATE_READY) {
                    val startedAt = prepareStartedAt
                    Log.i(TAG, "playback_stage=media3_state_ready duration_ms=${startedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0} operation_id=$operationId")
                    prepareStartedAt = null
                }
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
                Log.w(TAG, "playback_stage=media3_error code=${error.errorCodeName} exception=${error.javaClass.simpleName} operation_id=$operationId")
                if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && renewalGate.beginRenewal()) {
                    renewExpiredUrl()
                } else {
                    failCurrentTrack(PlaybackFailureClassifier.fromMedia3(error.errorCodeName))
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

    fun play(song: SongDto) = playQueue(listOf(song))

    fun playQueue(snapshot: List<SongDto>, selectedIndex: Int = 0) {
        if (snapshot.isEmpty() || _state.value.isBuffering) return
        trackLoadJob?.cancel()
        urlRenewalJob?.cancel()
        trackLoadJob = scope.launch {
            queue = PlaybackQueue().start(snapshot, selectedIndex)
            operationId = UUID.randomUUID().toString()
            Log.i(TAG, "playback_stage=song_selected operation_id=$operationId")
            player.repeatMode = Player.REPEAT_MODE_OFF
            publishQueue()
            queue.current?.let { selected ->
                _state.value = _state.value.copy(
                    song = selected,
                    isPlaying = false,
                    isBuffering = true,
                    positionMs = 0,
                    durationMs = selected.duration.toLong(),
                    message = null,
                    historyMessage = null,
                    historyRetryAvailable = false,
                )
            }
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
        if (_state.value.isBuffering) return
        val nextQueue = queue.next() ?: return
        queue = nextQueue
        publishQueue()
        requestCurrentTrack()
    }

    fun previous() {
        if (_state.value.isBuffering) return
        val previousQueue = queue.previous(player.currentPosition) ?: return
        if (previousQueue.currentIndex == queue.currentIndex) {
            player.seekTo(0)
            _state.value = _state.value.copy(positionMs = 0)
            return
        }
        queue = previousQueue
        publishQueue()
        requestCurrentTrack()
    }

    fun selectQueue(index: Int) {
        if (_state.value.isBuffering) return
        val selected = queue.select(index) ?: return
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
        prepareStartedAt = null
        if (operationId.isBlank()) operationId = UUID.randomUUID().toString()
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
        val requestStartedAt = SystemClock.elapsedRealtime()
        try {
            Log.i(TAG, "playback_stage=audio_url_started operation_id=$operationId")
            val response = repository.audioUrl(current.id, operationId)
            require(response.expiresIn == 1800 && response.url.startsWith("https://")) {
                "Backend mengembalikan signed URL yang tidak valid."
            }
            Log.i(TAG, "playback_stage=audio_url_received duration_ms=${SystemClock.elapsedRealtime() - requestStartedAt} expires_in=${response.expiresIn} operation_id=$operationId")
            prepareStartedAt = SystemClock.elapsedRealtime()
            Log.i(TAG, "playback_stage=media3_prepare result=started operation_id=$operationId")
            player.setMediaItem(MediaItem.fromUri(response.url))
            player.prepare()
            player.playWhenReady = true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val failure = PlaybackFailureClassifier.fromRequest(error)
            val status = (error as? retrofit2.HttpException)?.code()?.let { " status=$it" }.orEmpty()
            Log.w(TAG, "playback_stage=audio_url_error duration_ms=${SystemClock.elapsedRealtime() - requestStartedAt}$status code=${failure.code} exception=${error.javaClass.simpleName} operation_id=$operationId")
            failCurrentTrack(failure)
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
        operationId = UUID.randomUUID().toString()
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

    private fun failCurrentTrack(failure: PlaybackFailure) {
        prepareStartedAt = null
        _state.value = _state.value.copy(isPlaying = false, isBuffering = false, message = failure.message)
        Log.w(TAG, "playback_stage=complete result=failed code=${failure.code} operation_id=$operationId")
    }

    fun retryCurrentTrack() {
        if (queue.current == null || _state.value.isBuffering) return
        operationId = UUID.randomUUID().toString()
        _state.value = _state.value.copy(message = null, isPlaying = false, isBuffering = true)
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
        operationId = ""
        prepareStartedAt = null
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
            val refreshStartedAt = SystemClock.elapsedRealtime()
            try {
                val response = repository.audioUrl(currentSong.id, operationId)
                require(response.expiresIn == 1800 && response.url.startsWith("https://"))
                prepareStartedAt = SystemClock.elapsedRealtime()
                player.setMediaItem(MediaItem.fromUri(response.url), resumeAt)
                player.prepare()
                player.playWhenReady = true
                _state.value = _state.value.copy(message = null)
                Log.i(TAG, "playback_stage=signed_url_refresh result=success duration_ms=${SystemClock.elapsedRealtime() - refreshStartedAt} operation_id=$operationId")
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                val failure = PlaybackFailureClassifier.fromRequest(error)
                Log.w(TAG, "playback_stage=signed_url_refresh result=failed duration_ms=${SystemClock.elapsedRealtime() - refreshStartedAt} code=${failure.code} exception=${error.javaClass.simpleName} operation_id=$operationId")
                failCurrentTrack(failure)
            } finally {
                renewingUrl = false
            }
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 250L
        const val TAG = "MelodyPlayback"
    }
}
