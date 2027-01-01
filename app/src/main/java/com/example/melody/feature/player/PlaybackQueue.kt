package com.example.melody.feature.player

import com.example.melody.data.remote.catalog.dto.SongDto
import kotlin.random.Random

enum class RepeatMode {
    OFF, ONE, ALL;

    fun nextMode(): RepeatMode = when (this) {
        OFF -> ONE
        ONE -> ALL
        ALL -> OFF
    }
}

/** In-memory queue for one app playback session. Duplicate songs are allowed. */
data class PlaybackQueue(
    val songs: List<SongDto> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
) {
    val current: SongDto? get() = songs.getOrNull(currentIndex)
    val upcoming: List<SongDto> get() = if (currentIndex < 0) emptyList() else songs.drop(currentIndex + 1)
    val canAdvance: Boolean
        get() = currentIndex >= 0 && (currentIndex + 1 < songs.size || (repeatMode == RepeatMode.ALL && songs.isNotEmpty()))

    fun start(snapshot: List<SongDto>, selectedIndex: Int = 0): PlaybackQueue {
        require(snapshot.isNotEmpty()) { "Queue tidak boleh kosong." }
        require(selectedIndex in snapshot.indices) { "Posisi lagu tidak valid." }
        return copy(songs = snapshot.toList(), currentIndex = selectedIndex, shuffleEnabled = false)
    }

    fun add(song: SongDto): PlaybackQueue = copy(songs = songs + song)

    /** Select the next entry. Automatic repeat-one is handled by ExoPlayer to keep the same session. */
    fun next(): PlaybackQueue? = when {
        !canAdvance -> null
        currentIndex + 1 < songs.size -> copy(currentIndex = currentIndex + 1)
        else -> copy(currentIndex = 0)
    }

    /** Returns this queue when the current song should restart; otherwise selects the prior entry. */
    fun previous(positionMs: Long): PlaybackQueue? = when {
        currentIndex < 0 -> null
        positionMs > PREVIOUS_RESTART_THRESHOLD_MS -> this
        currentIndex > 0 -> copy(currentIndex = currentIndex - 1)
        repeatMode == RepeatMode.ALL && songs.isNotEmpty() -> copy(currentIndex = songs.lastIndex)
        else -> this
    }

    fun select(index: Int): PlaybackQueue? =
        if (index in songs.indices) copy(currentIndex = index) else null

    /** Index is an absolute queue index; the active and prior entries cannot be removed. */
    fun removeUpcoming(index: Int): PlaybackQueue? =
        if (index <= currentIndex || index !in songs.indices) null
        else copy(songs = songs.toMutableList().also { it.removeAt(index) })

    fun clearUpcoming(): PlaybackQueue =
        if (currentIndex < 0) copy(songs = emptyList())
        else copy(songs = songs.take(currentIndex + 1))

    fun withShuffle(enabled: Boolean, random: Random = Random.Default): PlaybackQueue {
        if (enabled == shuffleEnabled || currentIndex < 0) return copy(shuffleEnabled = enabled)
        if (!enabled) return copy(shuffleEnabled = false)
        val activeAndPast = songs.take(currentIndex + 1)
        val shuffledUpcoming = songs.drop(currentIndex + 1).shuffled(random)
        return copy(songs = activeAndPast + shuffledUpcoming, shuffleEnabled = true)
    }

    fun withRepeat(mode: RepeatMode): PlaybackQueue = copy(repeatMode = mode)

    companion object { const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L }
}
