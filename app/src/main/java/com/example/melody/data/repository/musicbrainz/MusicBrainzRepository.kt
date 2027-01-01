package com.example.melody.data.repository.musicbrainz

import com.example.melody.core.config.SupabaseConfig
import com.example.melody.data.remote.musicbrainz.MusicBrainzApi
import com.example.melody.data.remote.musicbrainz.MusicBrainzSearchRequest
import com.example.melody.data.remote.musicbrainz.MusicBrainzSearchResponse
import com.example.melody.data.session.AuthSessionManager
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

class MusicBrainzRepository @Inject constructor(
    private val api: MusicBrainzApi,
    private val sessions: AuthSessionManager,
    private val config: SupabaseConfig,
) {
    suspend fun search(entityType: String, query: String): MusicBrainzSearchResponse {
        require(entityType in ALLOWED_ENTITIES) { "Jenis metadata tidak valid." }
        val normalized = query.trim()
        require(normalized.isNotEmpty() && normalized.length <= 200) { "Isi pencarian 1–200 karakter." }
        val request = if (UUID_PATTERN.matches(normalized)) MusicBrainzSearchRequest(entityType,externalId=normalized.lowercase())
            else MusicBrainzSearchRequest(entityType,normalized)
        return authorized { api.search(it,request) }
    }

    suspend fun result(jobId: String): MusicBrainzSearchResponse {
        require(UUID_PATTERN.matches(jobId)) { "ID pencarian tidak valid." }
        return authorized { api.result(it, jobId) }
    }

    private suspend fun authorized(block: suspend (String) -> MusicBrainzSearchResponse): MusicBrainzSearchResponse {
        if (!config.isConfigured) throw IllegalStateException("Supabase belum dikonfigurasi.")
        val token = sessions.getValidAccessToken() ?: throw IllegalStateException("Silakan login kembali.")
        return try {
            block("Bearer $token")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val refreshed = sessions.refreshAccessToken() ?: throw IllegalStateException("Sesi login kedaluwarsa.")
            block("Bearer $refreshed")
        }
    }

    private companion object {
        val ALLOWED_ENTITIES = setOf("artist", "release", "recording")
        val UUID_PATTERN = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    }
}
