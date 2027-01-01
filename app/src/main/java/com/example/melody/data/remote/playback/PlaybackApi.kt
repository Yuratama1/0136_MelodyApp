package com.example.melody.data.remote.playback

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.Response

@Serializable
data class AudioUrlDto(val url: String, @SerialName("expires_in") val expiresIn: Int)

@Serializable
data class PublicFileUrlDto(val url: String, @SerialName("expires_in") val expiresIn: Int? = null)

@Serializable
data class PlayHistoryRequestDto(
    @SerialName("song_id") val songId: String,
    @SerialName("session_id") val sessionId: String,
)

@Serializable
data class PlayHistoryResponseDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("song_id") val songId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("played_at") val playedAt: String,
    val created: Boolean,
)

@Serializable
data class KtorApiErrorDto(val error: String)

interface PlaybackApi {
    @GET("api/v1/catalog-files/{kind}/{id}/public-url")
    suspend fun publicFileUrl(
        @Header("Authorization") authorization: String,
        @Path("kind") kind: String,
        @Path("id") catalogId: String,
    ): PublicFileUrlDto

    @POST("api/v1/songs/{id}/audio-url")
    suspend fun audioUrl(
        @Header("Authorization") authorization: String,
        @Header("X-Melody-Playback-Operation-Id") operationId: String,
        @Path("id") songId: String,
    ): Response<AudioUrlDto>

    @POST("api/v1/play-history")
    suspend fun recordPlayHistory(
        @Header("Authorization") authorization: String,
        @Body request: PlayHistoryRequestDto,
    ): PlayHistoryResponseDto
}
