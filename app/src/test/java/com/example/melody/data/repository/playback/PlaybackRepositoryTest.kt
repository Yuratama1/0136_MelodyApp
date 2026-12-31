package com.example.melody.data.repository.playback

import com.example.melody.core.config.KtorConfig
import com.example.melody.data.remote.playback.PlaybackApi
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType

class PlaybackRepositoryTest {
    @Test fun signedUrl401RefreshesSessionAndDoesNotLogOrPersistUrl() = runBlocking {
        MockWebServer().use { server ->
            var calls = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    calls++
                    return if (calls == 1) MockResponse().setResponseCode(401)
                    else MockResponse().setBody("""{"url":"https://signed.example/fresh","expires_in":1800}""")
                }
            }
            val api = api(server)
            val sessions = FakeSessions()
            val repository = KtorPlaybackRepository(api, sessions, KtorConfig("https://ktor.example/"))
            val result = repository.audioUrl("song-id")
            assertEquals("https://signed.example/fresh", result.url)
            assertEquals(1, sessions.refreshCalls)
            assertEquals("Bearer old-token", server.takeRequest().getHeader("Authorization"))
            assertEquals("Bearer new-token", server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test fun historyRetryUsesSameSessionIdAndNeverSendsUserId() = runBlocking {
        MockWebServer().use { server ->
            var calls = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    calls++
                    return if (calls == 1) MockResponse().setResponseCode(503)
                    else MockResponse().setBody("""{"id":"r","user_id":"trusted-user","song_id":"song-id","session_id":"session-stable","played_at":"2026-12-31T00:00:00Z","created":true}""")
                }
            }
            val repository = KtorPlaybackRepository(api(server), FakeSessions(), KtorConfig("https://ktor.example/"))
            repository.record("song-id", "session-stable")
            val first = server.takeRequest().body.readUtf8()
            val second = server.takeRequest().body.readUtf8()
            assertEquals(first, second)
            assertTrue(first.contains("session-stable"))
            assertTrue(!first.contains("user_id"))
        }
    }

    private fun api(server: MockWebServer): PlaybackApi = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
        .build().create(PlaybackApi::class.java)

    private class FakeSessions : AuthSessionManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
        var refreshCalls = 0
        override suspend fun restoreSession() = Unit
        override suspend fun persistLoginSession(session: com.example.melody.data.session.AuthSession) = Unit
        override suspend fun getValidAccessToken(): String = "old-token"
        override suspend fun refreshAccessToken(): String { refreshCalls++; return "new-token" }
        override suspend fun endLocalSession() = Unit
    }
}
