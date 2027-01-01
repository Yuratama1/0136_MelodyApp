package com.example.melody.feature.player

import com.example.melody.data.remote.catalog.dto.SongDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackQueueTest {
    private val songs = (1..5).map { song(it.toString()) }

    @Test fun directSongStartsOneEntryAndAddAllowsDuplicates() {
        val queue = PlaybackQueue().start(listOf(songs[0])).add(songs[0])
        assertEquals(2, queue.songs.size)
        assertEquals(songs[0], queue.current)
        assertEquals(listOf(songs[0]), queue.upcoming)
    }

    @Test fun nextAndPreviousFollowQueueAndThreeSecondRule() {
        val queue = PlaybackQueue().start(songs, 2)
        assertEquals(songs[3], queue.next()?.current)
        assertEquals(songs[1], queue.previous(3_000)?.current)
        assertEquals(2, queue.previous(3_001)?.currentIndex)
        assertNull(PlaybackQueue().start(listOf(songs[0])).next())
    }

    @Test fun repeatAllWrapsAndManualNextWorksWithRepeatOne() {
        val queue = PlaybackQueue().start(songs).withRepeat(RepeatMode.ALL)
        assertEquals(songs[0], queue.copy(currentIndex = songs.lastIndex).next()?.current)
        assertEquals(songs[1], queue.withRepeat(RepeatMode.ONE).next()?.current)
    }

    @Test fun canAdvanceMatchesNextAvailabilityForMiniPlayer() {
        val single = PlaybackQueue().start(listOf(songs[0]))
        assertFalse(single.canAdvance)
        assertFalse(single.withRepeat(RepeatMode.ONE).canAdvance)
        assertTrue(single.withRepeat(RepeatMode.ALL).canAdvance)
        assertTrue(PlaybackQueue().start(songs).canAdvance)
        assertFalse(PlaybackQueue().start(songs, songs.lastIndex).canAdvance)
    }

    @Test fun selectingQueueEntryChangesActiveSongAndRejectsInvalidIndex() {
        val queue = PlaybackQueue().start(songs, 1)

        assertEquals(songs[3], queue.select(3)?.current)
        assertNull(queue.select(-1))
        assertNull(queue.select(songs.size))
    }

    @Test fun repeatModeCyclesOffOneAllThenOff() {
        assertEquals(RepeatMode.ONE, RepeatMode.OFF.nextMode())
        assertEquals(RepeatMode.ALL, RepeatMode.ONE.nextMode())
        assertEquals(RepeatMode.OFF, RepeatMode.ALL.nextMode())
    }

    @Test fun shuffleKeepsActiveSongAndRandomizesOnlyUpcoming() {
        val queue = PlaybackQueue().start(songs, 1).withShuffle(true, Random(17))
        assertEquals(songs[1], queue.current)
        assertEquals(songs.take(2), queue.songs.take(2))
        assertEquals(songs.drop(2).toSet(), queue.upcoming.toSet())
        assertTrue(queue.shuffleEnabled)
    }

    @Test fun removeAndClearOnlyAffectUpcoming() {
        val queue = PlaybackQueue().start(songs, 1)
        assertNull(queue.removeUpcoming(1))
        val removed = queue.removeUpcoming(3)!!
        assertEquals(songs[1], removed.current)
        assertTrue(removed.songs.contains(songs[2]))
        assertFalse(removed.songs.contains(songs[3]))
        val cleared = removed.clearUpcoming()
        assertEquals(listOf(songs[0], songs[1]), cleared.songs)
        assertEquals(songs[1], cleared.current)
    }

    private fun song(id: String) = SongDto(
        id = id,
        title = "Song $id",
        artistId = "artist",
        duration = 100_000,
        audioPath = "$id.mp3",
    )
}
