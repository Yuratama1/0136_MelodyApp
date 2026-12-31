package com.example.melody.feature.player

/** Counts progressing media time only while ExoPlayer reports audible playback. */
class PlaybackThresholdTracker(durationMs: Long) {
    val thresholdMs: Long = if (durationMs <= 0L) Long.MAX_VALUE else minOf(30_000L, durationMs / 2L)

    private var playing = false
    private var previousPosition: Long? = null
    private var previousElapsed: Long? = null
    private var countedMs = 0L
    private var reached = false

    fun setPlaying(value: Boolean) {
        playing = value
        resetSample()
    }

    /** Call for every explicit seek/discontinuity so a jump cannot count as listened audio. */
    fun onSeek() = resetSample()

    /** Returns true once, when validated advancing playback crosses the D-13 threshold. */
    fun sample(positionMs: Long, elapsedRealtimeMs: Long): Boolean {
        if (!playing) return false
        val position = positionMs.coerceAtLeast(0L)
        val previous = previousPosition
        val priorElapsed = previousElapsed
        previousPosition = position
        previousElapsed = elapsedRealtimeMs
        if (previous != null && priorElapsed != null) {
            val mediaDelta = position - previous
            val wallDelta = elapsedRealtimeMs - priorElapsed
            if (mediaDelta > 0L && wallDelta > 0L && mediaDelta <= wallDelta + MAX_CLOCK_TOLERANCE_MS) {
                countedMs += minOf(mediaDelta, wallDelta)
            }
        }
        if (!reached && countedMs >= thresholdMs) {
            reached = true
            return true
        }
        return false
    }

    fun countedPlaybackMs(): Long = countedMs

    private fun resetSample() {
        previousPosition = null
        previousElapsed = null
    }

    private companion object { const val MAX_CLOCK_TOLERANCE_MS = 100L }
}

/** A playback error may renew its 30-minute signed URL once per playback session. */
class SignedUrlRenewalGate {
    private var used = false
    fun beginRenewal(): Boolean {
        if (used) return false
        used = true
        return true
    }
}
