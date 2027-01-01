package com.example.melody.data.remote.musicbrainz

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface MusicBrainzApi {
    @POST("functions/v1/musicbrainz-search")
    suspend fun search(
        @Header("Authorization") authorization: String,
        @Body request: MusicBrainzSearchRequest,
    ): MusicBrainzSearchResponse

    @GET("functions/v1/musicbrainz-result")
    suspend fun result(
        @Header("Authorization") authorization: String,
        @Query("job_id") jobId: String,
    ): MusicBrainzSearchResponse
}

@Serializable
data class MusicBrainzSearchRequest(
    @SerialName("entity_type") val entityType: String,
    val query: String? = null,
    @SerialName("external_id") val externalId: String? = null,
)

@Serializable
data class MusicBrainzSearchResponse(
    val status: String,
    @SerialName("job_id") val jobId: String? = null,
    val source: String? = null,
    val result: JsonElement? = null,
    val error: JsonElement? = null,
)
