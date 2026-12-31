package com.example.melody.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackThresholdTrackerTest {
    @Test fun thresholdUsesThirtySecondsOrHalfDuration() {
        assertEquals(10_000L, PlaybackThresholdTracker(20_000).thresholdMs)
        assertEquals(30_000L, PlaybackThresholdTracker(180_000).thresholdMs)
    }

    @Test fun countsOnlyProgressDuringPlayingAndEmitsOnce() {
        val tracker = PlaybackThresholdTracker(4_000)
        tracker.setPlaying(true)
        assertFalse(tracker.sample(0, 0))
        assertFalse(tracker.sample(900, 900))
        assertTrue(tracker.sample(2_000, 2_000))
        assertFalse(tracker.sample(3_000, 3_000))
    }

    @Test fun pauseAndBufferingDoNotCount() {
        val tracker = PlaybackThresholdTracker(4_000)
        tracker.setPlaying(true)
        tracker.sample(0, 0)
        tracker.sample(800, 800)
        tracker.setPlaying(false)
        tracker.sample(2_800, 2_800)
        assertEquals(800L, tracker.countedPlaybackMs())
        tracker.setPlaying(true)
        tracker.sample(2_800, 2_800)
        tracker.sample(3_500, 3_500)
        assertEquals(1_500L, tracker.countedPlaybackMs())
    }

    @Test fun seekJumpDoesNotCountAndNextAudibleProgressDoes() {
        val tracker = PlaybackThresholdTracker(4_000)
        tracker.setPlaying(true)
        tracker.sample(100, 0)
        tracker.sample(600, 500)
        tracker.onSeek()
        tracker.sample(3_000, 600)
        assertEquals(500L, tracker.countedPlaybackMs())
        tracker.sample(3_500, 1_100)
        assertEquals(1_000L, tracker.countedPlaybackMs())
    }

    @Test fun reachedThresholdIsOneShotAcrossPauseResume() {
        val tracker = PlaybackThresholdTracker(2_000)
        tracker.setPlaying(true)
        tracker.sample(0, 0)
        assertTrue(tracker.sample(1_000, 1_000))
        tracker.setPlaying(false)
        tracker.setPlaying(true)
        tracker.sample(1_000, 1_001)
        assertFalse(tracker.sample(1_100, 1_101))
    }

    @Test fun expiredSignedUrlCanBeRenewedOncePerSession() {
        val gate = SignedUrlRenewalGate()
        assertTrue(gate.beginRenewal())
        assertFalse(gate.beginRenewal())
    }
}
