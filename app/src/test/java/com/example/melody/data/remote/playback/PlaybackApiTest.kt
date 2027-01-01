package com.example.melody.data.remote.playback

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit

class PlaybackApiTest {
    @Test fun mapsSignedUrlAndHistoryAndSendsBearerWithoutUserIdentity() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"url":"https://signed.example/audio","expires_in":1800}"""))
            server.enqueue(MockResponse().setBody("""{"id":"record-id","user_id":"server-user","song_id":"song-id","session_id":"session-id","played_at":"2026-12-31T00:00:00Z","created":true}"""))
            server.enqueue(MockResponse().setBody("""{"url":"https://project.supabase.co/storage/v1/object/public/album-artwork/catalog-id/uuid.jpg","expires_in":null}"""))
            val api = Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(
                Json.asConverterFactory("application/json".toMediaType()),
            ).build().create(PlaybackApi::class.java)

            val signedResponse = api.audioUrl("Bearer access-secret-fixture", "operation-fixture", "song-id")
            val signedRequest = server.takeRequest()
            val signed = requireNotNull(signedResponse.body())
            assertEquals(200, signedResponse.code())
            assertEquals("POST", signedRequest.method)
            assertEquals("Bearer access-secret-fixture", signedRequest.getHeader("Authorization"))
            assertEquals("operation-fixture", signedRequest.getHeader("X-Melody-Playback-Operation-Id"))
            assertEquals(1800, signed.expiresIn)
            assertEquals("https://signed.example/audio", signed.url)

            val recorded = api.recordPlayHistory(
                "Bearer access-secret-fixture",
                PlayHistoryRequestDto(songId = "song-id", sessionId = "session-id"),
            )
            val historyRequest = server.takeRequest()
            assertEquals("/api/v1/play-history", historyRequest.path)
            assertEquals("Bearer access-secret-fixture", historyRequest.getHeader("Authorization"))
            assertEquals("""{"song_id":"song-id","session_id":"session-id"}""", historyRequest.body.readUtf8())
            assertEquals("server-user", recorded.userId)
            assertEquals("session-id", recorded.sessionId)

            val image = api.publicFileUrl("Bearer access-secret-fixture", "artwork", "album-id")
            val imageRequest = server.takeRequest()
            assertEquals("GET", imageRequest.method)
            assertEquals("/api/v1/catalog-files/artwork/album-id/public-url", imageRequest.path)
            assertEquals("Bearer access-secret-fixture", imageRequest.getHeader("Authorization"))
            assertEquals("https://project.supabase.co/storage/v1/object/public/album-artwork/catalog-id/uuid.jpg", image.url)
            assertEquals(null, image.expiresIn)
        }
    }
}
