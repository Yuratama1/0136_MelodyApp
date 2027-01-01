package com.example.melody.data.remote.storage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

@Serializable
data class CatalogUploadResponseDto(
    @SerialName("operation_id") val operationId: String,
    val bucket: String,
    @SerialName("object_path") val objectPath: String,
    @SerialName("previous_path") val previousPath: String? = null,
)

@Serializable data class CreatedItem(val id: String, val path: String? = null)

interface CatalogFileApi {
    @POST("api/v1/admin/catalog")
    suspend fun create(@Header("Authorization") authorization: String, @Body body: RequestBody): CreatedItem

    @POST("api/v1/catalog-files/{kind}/{id}")
    suspend fun upload(
        @Header("Authorization") authorization: String,
        @Header("X-Expected-Path") expectedPath: String,
        @Header("X-File-Name") fileName: String,
        @Header("Content-Type") contentType: String,
        @Path("kind") kind: String,
        @Path("id") catalogId: String,
        @Body body: RequestBody,
    ): CatalogUploadResponseDto
}
