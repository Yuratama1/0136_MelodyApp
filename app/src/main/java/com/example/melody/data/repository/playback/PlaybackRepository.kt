package com.example.melody.data.repository.playback

import android.util.Log
import com.example.melody.core.config.KtorConfig
import com.example.melody.data.remote.playback.AudioUrlDto
import com.example.melody.data.remote.playback.PlayHistoryRequestDto
import com.example.melody.data.remote.playback.PlaybackApi
import com.example.melody.data.remote.playback.PublicFileUrlDto
import com.example.melody.data.session.AuthSessionManager
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException

interface PlaybackRepository {
    suspend fun audioUrl(songId: String, operationId: String): AudioUrlDto
    suspend fun publicArtworkUrl(kind: String, catalogId: String): PublicFileUrlDto
    suspend fun record(songId: String, sessionId: String)
}

class KtorPlaybackRepository @Inject constructor(
    private val api: PlaybackApi,
    private val sessionManager: AuthSessionManager,
    private val config: KtorConfig,
) : PlaybackRepository {
    override suspend fun audioUrl(songId: String, operationId: String): AudioUrlDto {
        requireConfigured()
        val token = sessionManager.getValidAccessToken() ?: throw PlaybackAuthenticationException()
        return try {
            requestAudioUrl(token, songId, operationId)
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val refreshed = sessionManager.refreshAccessToken() ?: throw PlaybackAuthenticationException()
            requestAudioUrl(refreshed, songId, operationId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            logWarning("playback_stage=audio_url_http_error exception=${error.javaClass.simpleName} operation_id=$operationId")
            throw error
        }
    }

    private suspend fun requestAudioUrl(token: String, songId: String, operationId: String): AudioUrlDto {
        val response = api.audioUrl("Bearer $token", operationId, songId)
        if (!response.isSuccessful) {
            logWarning("playback_stage=audio_url_http_error status=${response.code()} operation_id=$operationId")
            throw HttpException(response)
        }
        val body = response.body() ?: throw IllegalStateException("Audio URL response body is empty")
        logInfo("playback_stage=audio_url_http_success status=${response.code()} expires_in=${body.expiresIn} operation_id=$operationId")
        return body
    }

    private fun logInfo(message: String) {
        try {
            Log.i(TAG, message)
        } catch (_: RuntimeException) {
            // Android's Log methods are unimplemented in the local JVM unit-test runtime.
        }
    }

    private fun logWarning(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: RuntimeException) {
            // Android's Log methods are unimplemented in the local JVM unit-test runtime.
        }
    }

    override suspend fun publicArtworkUrl(kind: String, catalogId: String): PublicFileUrlDto {
        requireConfigured()
        require(kind == "artwork" || kind == "artist") { "Jenis gambar katalog tidak valid." }
        val token = sessionManager.getValidAccessToken() ?: throw PlaybackAuthenticationException()
        return api.publicFileUrl("Bearer $token", kind, catalogId)
    }

    override suspend fun record(songId: String, sessionId: String) {
        requireConfigured()
        val request = PlayHistoryRequestDto(songId, sessionId)
        var token = sessionManager.getValidAccessToken() ?: throw PlaybackAuthenticationException()
        var refreshedAfterUnauthorized = false
        var retry = 0
        while (true) {
            try {
                api.recordPlayHistory("Bearer $token", request)
                return
            } catch (error: HttpException) {
                if (error.code() == 401 && !refreshedAfterUnauthorized) {
                    token = sessionManager.refreshAccessToken() ?: throw PlaybackAuthenticationException()
                    refreshedAfterUnauthorized = true
                    continue
                }
                if (error.code() !in RETRYABLE_STATUS || retry >= MAX_RETRIES) throw error
            } catch (error: IOException) {
                if (retry >= MAX_RETRIES) throw error
            } catch (cancellation: CancellationException) {
                throw cancellation
            }
            delay(RETRY_DELAYS_MS[retry])
            retry += 1
            token = sessionManager.getValidAccessToken() ?: throw PlaybackAuthenticationException()
        }
    }

    private fun requireConfigured() {
        check(config.isConfigured) { config.validationError() ?: "Ktor backend belum dikonfigurasi." }
    }

    private companion object {
        const val TAG = "MelodyPlayback"
        const val MAX_RETRIES = 3
        val RETRYABLE_STATUS = setOf(502, 503)
        val RETRY_DELAYS_MS = longArrayOf(400, 800, 1600)
    }
}

class PlaybackAuthenticationException : IllegalStateException("Sesi tidak tersedia. Login kembali lalu coba lagi.")
