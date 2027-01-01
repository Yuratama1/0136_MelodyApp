package com.example.melody.data.remote.catalog.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SongDto(
    val id: String,
    val title: String,
    @SerialName("artist_id") val artistId: String,
    @SerialName("album_id") val albumId: String? = null,
    @SerialName("genre_id") val genreId: String? = null,
    val duration: Int,
    @SerialName("audio_path") val audioPath: String,
    @SerialName("external_id") val externalId: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class ArtistDto(
    val id: String,
    val name: String,
    val bio: String? = null,
    @SerialName("image_path") val imagePath: String? = null,
)

@Serializable
data class AlbumDto(
    val id: String,
    val title: String,
    @SerialName("artist_id") val artistId: String,
    @SerialName("release_year") val releaseYear: Int? = null,
    @SerialName("cover_path") val coverPath: String? = null,
)

@Serializable
data class GenreDto(
    val id: String,
    val name: String,
    val description: String? = null,
)

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val avatar: String? = null,
    val role: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class PlaylistDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val description: String? = null,
    @SerialName("cover_path") val coverPath: String? = null,
)

@Serializable
data class PlaylistSongDto(
    @SerialName("playlist_id") val playlistId: String,
    @SerialName("song_id") val songId: String,
    @SerialName("added_at") val addedAt: String? = null,
    val position: Int,
)

@Serializable
data class FavoriteDto(
    @SerialName("user_id") val userId: String,
    @SerialName("song_id") val songId: String,
)

@Serializable
data class PlayHistoryDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("song_id") val songId: String,
    @SerialName("played_at") val playedAt: String,
)

@Serializable
data class UpsertPlaylistDto(
    @SerialName("user_id") val userId: String,
    val name: String,
    val description: String? = null,
)

@Serializable
data class UpdatePlaylistDto(val name: String)

@Serializable
data class UpdatePlaylistCoverDto(@SerialName("cover_path") val coverPath: String)

@Serializable
data class UpsertFavoriteDto(
    @SerialName("user_id") val userId: String,
    @SerialName("song_id") val songId: String,
)

@Serializable
data class UpsertPlaylistSongDto(
    @SerialName("playlist_id") val playlistId: String,
    @SerialName("song_id") val songId: String,
    val position: Int,
)

@Serializable data class UpsertGenreDto(val name: String, val description: String?)
@Serializable data class UpsertArtistDto(val name: String, val bio: String?)
@Serializable data class UpsertAlbumDto(val title: String, @SerialName("artist_id") val artistId: String, @SerialName("release_year") val releaseYear: Int?)
@Serializable data class UpsertSongDto(
    val title: String, @SerialName("artist_id") val artistId: String,
    @SerialName("album_id") val albumId: String?, @SerialName("genre_id") val genreId: String?,
    val duration: Int, @SerialName("external_id") val externalId: String?,
)
