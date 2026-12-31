package com.example.melody.data.repository.playback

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
    suspend fun audioUrl(songId: String): AudioUrlDto
    suspend fun publicArtworkUrl(kind: String, catalogId: String): PublicFileUrlDto
    suspend fun record(songId: String, sessionId: String)
}

class KtorPlaybackRepository @Inject constructor(
    private val api: PlaybackApi,
    private val sessionManager: AuthSessionManager,
    private val config: KtorConfig,
) : PlaybackRepository {
    override suspend fun audioUrl(songId: String): AudioUrlDto {
        requireConfigured()
        val token = sessionManager.getValidAccessToken() ?: throw PlaybackAuthenticationException()
        return try {
            api.audioUrl("Bearer $token", songId)
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val refreshed = sessionManager.refreshAccessToken() ?: throw PlaybackAuthenticationException()
            api.audioUrl("Bearer $refreshed", songId)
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
        const val MAX_RETRIES = 3
        val RETRYABLE_STATUS = setOf(502, 503)
        val RETRY_DELAYS_MS = longArrayOf(400, 800, 1600)
    }
}

class PlaybackAuthenticationException : IllegalStateException("Sesi tidak tersedia. Login kembali lalu coba lagi.")
