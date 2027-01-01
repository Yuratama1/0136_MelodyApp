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

    @Test fun adminMetadataUsesPostgrestWithUserSession() = runBlocking {
        MockWebServer().use { server ->
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
                .build().create(SupabaseCatalogApi::class.java)
            val repository = SupabaseCatalogRepository(
                api, CoverSessions(), SupabaseConfig("https://project.supabase.co", "sb_publishable_fixture")
            )
            val records = mapOf(
                "genres" to """[{"id":"g","name":"Pop"}]""",
                "artists" to """[{"id":"a","name":"Artist"}]""",
                "albums" to """[{"id":"b","title":"Album","artist_id":"a"}]""",
                "songs" to """[{"id":"s","title":"Song","artist_id":"a","duration":100,"audio_path":"s/music.mp3"}]"""
            )
            suspend fun verify(table: String, method: String, action: suspend () -> Unit) {
                server.enqueue(MockResponse().setBody(records.getValue(table)))
                action()
                val request = server.takeRequest()
                assertEquals(method, request.method)
                assertEquals("/rest/v1/$table", request.requestUrl?.encodedPath)
                assertEquals("Bearer stale-token", request.getHeader("Authorization"))
                assertEquals("return=representation", request.getHeader("Prefer"))
                val body = request.body.readUtf8()
                check("_path" !in body && "\"id\"" !in body)
                if (method == "POST") assertEquals(null, request.requestUrl?.query)
                else check(request.requestUrl?.queryParameter("id")?.startsWith("eq.") == true)
            }
            for (id in listOf(null, "existing")) {
                val method = if (id == null) "POST" else "PATCH"
                verify("genres", method) { repository.saveGenre(id?.let { "g" }, "Pop", null) }
                verify("artists", method) { repository.saveArtist(id?.let { "a" }, "Artist", null, null) }
                verify("albums", method) { repository.saveAlbum(id?.let { "b" }, "Album", "a", null, null) }
            }
            verify("songs", "PATCH") {
                repository.saveSong("s", "Song", "a", null, null, 100, "s/music.mp3", null)
            }
            for (table in records.keys) {
                verify(table, "DELETE") { repository.deleteCatalog(table.dropLast(1), "existing") }
            }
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
