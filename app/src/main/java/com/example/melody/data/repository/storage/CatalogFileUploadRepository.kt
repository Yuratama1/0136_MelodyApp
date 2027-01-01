package com.example.melody.data.repository.storage

import com.example.melody.data.remote.storage.CatalogFileApi
import com.example.melody.data.remote.storage.CatalogUploadResponseDto
import com.example.melody.data.session.AuthSessionManager
import android.util.Log
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import retrofit2.HttpException

enum class CatalogFileKind(val pathSegment: String) {
    AUDIO("audio"), ALBUM_ARTWORK("artwork"), ARTIST_IMAGE("artist"),
}

class CatalogFileUploadRepository @Inject constructor(
    private val api: CatalogFileApi,
    private val sessions: AuthSessionManager,
) {
    suspend fun create(metadata: kotlinx.serialization.json.JsonObject, kind: CatalogFileKind?, file: File?, mime: String?) {
        val form = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("metadata",metadata.toString())
        if (file != null) {
            validate(requireNotNull(kind),file,requireNotNull(mime))
            form.addFormDataPart("file",file.name,CountingFileRequestBody(file, mime))
        }
        val token = sessions.getValidAccessToken() ?: throw StorageUploadAuthenticationException()
        val requestBody = form.build()
        runCatching {
            Log.i("MelodyUpload", "multipart_cache_bytes=${file?.length() ?: 0L} request_body_bytes=${requestBody.contentLength()}")
        }
        val created = api.create("Bearer $token",requestBody)
        check(created.id.isNotBlank() && (file == null || created.path?.startsWith(created.id+"/") == true))
    }

    suspend fun upload(
        kind: CatalogFileKind,
        catalogId: String,
        file: File,
        mimeType: String,
        expectedPath: String?,
    ): CatalogUploadResponseDto {
        validate(kind, file, mimeType)
        val token = sessions.getValidAccessToken() ?: throw StorageUploadAuthenticationException()
        return try {
            send(token, kind, catalogId, file, mimeType, expectedPath)
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val refreshed = sessions.refreshAccessToken() ?: throw StorageUploadAuthenticationException()
            send(refreshed, kind, catalogId, file, mimeType, expectedPath)
        } catch (cancellation: CancellationException) {
            throw cancellation
        }
    }

    private suspend fun send(
        token: String,
        kind: CatalogFileKind,
        catalogId: String,
        file: File,
        mimeType: String,
        expectedPath: String?,
    ): CatalogUploadResponseDto {
        val fileName = file.name
        require(fileName.isNotBlank() && fileName.length <= 160 && fileName == File(fileName).name &&
            !fileName.contains("..") && fileName.none { it.code < 0x20 || it == ':' }) {
            "Nama file tidak valid."
        }
        return api.upload(
            authorization = "Bearer $token",
            expectedPath = expectedPath ?: "none",
            fileName = fileName,
            contentType = mimeType,
            kind = kind.pathSegment,
            catalogId = catalogId,
            body = file.asRequestBody(mimeType.toMediaType()),
        )
    }

    private fun validate(kind: CatalogFileKind, file: File, mime: String) {
        require(file.isFile && file.length() > 0L) { "File katalog tidak tersedia atau kosong." }
        val normalizedMime = mime.substringBefore(';').lowercase()
        val extension = file.extension.lowercase()
        val allowed = when (kind) {
            CatalogFileKind.AUDIO -> mapOf("audio/mpeg" to (20L to setOf("mp3")), "audio/wav" to (50L to setOf("wav")))
            CatalogFileKind.ALBUM_ARTWORK, CatalogFileKind.ARTIST_IMAGE -> mapOf(
                "image/jpeg" to (5L to setOf("jpg", "jpeg")),
                "image/png" to (5L to setOf("png")),
                "image/webp" to (5L to setOf("webp")),
            )
        }
        val constraints = allowed[normalizedMime] ?: throw IllegalArgumentException("Jenis media tidak didukung.")
        val (limitMiB, extensions) = constraints
        require(extension in extensions) { "Ekstensi file tidak sesuai dengan MIME type." }
        require(file.length() <= limitMiB * MIB) { "Ukuran file melebihi batas ${limitMiB} MiB." }
    }

    private companion object { const val MIB = 1024L * 1024L }
}

internal class CountingFileRequestBody(private val file: File, mime: String) : RequestBody() {
    private val delegate = file.asRequestBody(mime.toMediaType())
    override fun contentType() = delegate.contentType()
    override fun contentLength() = delegate.contentLength()
    override fun writeTo(sink: BufferedSink) {
        var written = 0L
        val counting = object : ForwardingSink(sink) {
            override fun write(source: okio.Buffer, byteCount: Long) {
                super.write(source, byteCount)
                written += byteCount
            }
        }.buffer()
        delegate.writeTo(counting)
        counting.flush()
        runCatching { Log.i("MelodyUpload", "file_part_write_bytes=$written declared_bytes=${contentLength()}") }
    }
}

class StorageUploadAuthenticationException : IllegalStateException("Sesi tidak tersedia. Login kembali lalu coba lagi.")
