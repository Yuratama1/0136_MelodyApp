package com.example.melody.data.repository.catalog

import com.example.melody.core.config.SupabaseConfig
import com.example.melody.data.remote.catalog.SupabaseCatalogApi
import com.example.melody.data.session.AuthSession
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class PlaylistCoverRepositoryTest {
    @Test fun playlistCoverPatchRefreshesAuthAfter401AndRetriesSamePath() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setBody("""[{"id":"playlist-id","user_id":"owner-id","name":"Mix","cover_path":"/data/user/0/app/files/playlist-covers/playlist-id/new.png"}]"""))
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
                .build().create(SupabaseCatalogApi::class.java)
            val sessions = CoverSessions()
            val repository = SupabaseCatalogRepository(
                api,
                sessions,
                SupabaseConfig("https://project.supabase.co", "sb_publishable_fixture"),
            )
            val updated = repository.updatePlaylistCover(
                "playlist-id",
                "/data/user/0/app/files/playlist-covers/playlist-id/new.png",
            )
            assertEquals(2, server.requestCount)
            assertEquals("Bearer stale-token", server.takeRequest().getHeader("Authorization"))
            val retry = server.takeRequest()
            assertEquals("Bearer refreshed-token", retry.getHeader("Authorization"))
            assertEquals("PATCH", retry.method)
            assertEquals("/data/user/0/app/files/playlist-covers/playlist-id/new.png", updated.coverPath)
            assertEquals(1, sessions.refreshCount)
        }
    }

    private class CoverSessions : AuthSessionManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
        var refreshCount = 0
        override suspend fun restoreSession() = Unit
        override suspend fun persistLoginSession(session: AuthSession) = Unit
        override suspend fun getValidAccessToken(): String = "stale-token"
        override suspend fun refreshAccessToken(): String { refreshCount++; return "refreshed-token" }
        override suspend fun endLocalSession() = Unit
    }
}
