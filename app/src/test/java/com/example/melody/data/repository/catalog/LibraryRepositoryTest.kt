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
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class LibraryRepositoryTest {
    @Test
    fun reopeningPlaylistRebuildsSongOrderFromPersistedMembershipRows() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""[{"playlist_id":"p1","song_id":"s2","position":1},{"playlist_id":"p1","song_id":"s1","position":2}]"""))
            server.enqueue(MockResponse().setBody("""[{"id":"s1","title":"Alpha","artist_id":"a1","duration":90000,"audio_path":"1.mp3"},{"id":"s2","title":"Zulu","artist_id":"a1","duration":90000,"audio_path":"2.mp3"}]"""))

            val repository = repository(server)
            val contents = repository.loadPlaylist(playlist("p1"))

            assertEquals(listOf("s2", "s1"), contents.songs.map { it.id })
            assertEquals("eq.p1", server.takeRequest().requestUrl?.queryParameter("playlist_id"))
            assertTrue(server.takeRequest().requestUrl?.queryParameter("id").orEmpty().contains("s2"))
        }
    }

    @Test
    fun loadLibraryReadsOwnedCollectionsAndKeepsRecentlyPlayedOrder() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""[{"id":"p1","user_id":"u1","name":"Mix"}]"""))
            server.enqueue(MockResponse().setBody("""[{"user_id":"u1","song_id":"fav1"}]"""))
            server.enqueue(MockResponse().setBody("""[{"id":"fav1","title":"Favorite","artist_id":"a1","duration":90000,"audio_path":"fav.mp3"}]"""))
            server.enqueue(MockResponse().setBody("""[{"id":"h1","user_id":"u1","song_id":"recent1","played_at":"2027-01-01T12:00:00Z"},{"id":"h2","user_id":"u1","song_id":"fav1","played_at":"2027-01-01T11:00:00Z"}]"""))
            server.enqueue(MockResponse().setBody("""[{"id":"fav1","title":"Favorite","artist_id":"a1","duration":90000,"audio_path":"fav.mp3"},{"id":"recent1","title":"Recent","artist_id":"a1","duration":90000,"audio_path":"recent.mp3"}]"""))

            val repository = repository(server)
            val library = repository.loadLibrary()

            assertEquals(listOf("p1"), library.playlists.map { it.id })
            assertEquals(listOf("fav1"), library.favoriteSongs.map { it.id })
            assertEquals(listOf("recent1", "fav1"), library.recentlyPlayedSongs.map { it.id })
            val requests = (0 until 5).map { server.takeRequest() }
            assertTrue(requests.all { it.getHeader("Authorization") == "Bearer owner-token" })
            assertEquals(
                listOf("/rest/v1/playlists", "/rest/v1/favorites", "/rest/v1/songs", "/rest/v1/play_history", "/rest/v1/songs"),
                requests.map { it.requestUrl?.encodedPath },
            )
        }
    }

    @Test
    fun playlistAndFavoriteMutationsUseOwnerSessionAndPostgrestConflictHandling() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""[{"id":"p1","user_id":"u1","name":"Road"}]"""))
            server.enqueue(MockResponse().setBody("""[{"playlist_id":"p1","song_id":"old","position":4}]"""))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))

            val repository = repository(server)
            assertEquals("p1", repository.createPlaylist("u1", "Road").id)
            repository.addSongToPlaylist("p1", "s1")
            repository.removeSongFromPlaylist("p1", "s1")
            repository.setFavorite("u1", "s1", favorite = true)
            repository.setFavorite("u1", "s1", favorite = false)
            repository.deletePlaylist("p1")

            val create = server.takeRequest()
            assertEquals("POST", create.method)
            assertEquals("/rest/v1/playlists", create.requestUrl?.encodedPath)
            assertTrue(create.body.readUtf8().contains("\"user_id\":\"u1\""))
            assertEquals("Bearer owner-token", create.getHeader("Authorization"))

            val membershipRead = server.takeRequest()
            assertEquals("GET", membershipRead.method)
            assertEquals("/rest/v1/playlist_songs", membershipRead.requestUrl?.encodedPath)
            assertEquals("eq.p1", membershipRead.requestUrl?.queryParameter("playlist_id"))

            val add = server.takeRequest()
            assertEquals("POST", add.method)
            assertEquals("resolution=ignore-duplicates,return=minimal", add.getHeader("Prefer"))
            assertTrue(add.body.readUtf8().contains("\"position\":5"))

            val remove = server.takeRequest()
            assertEquals("DELETE", remove.method)
            assertEquals("eq.p1", remove.requestUrl?.queryParameter("playlist_id"))
            assertEquals("eq.s1", remove.requestUrl?.queryParameter("song_id"))

            val addFavorite = server.takeRequest()
            assertEquals("POST", addFavorite.method)
            assertEquals("resolution=ignore-duplicates,return=minimal", addFavorite.getHeader("Prefer"))
            assertTrue(addFavorite.body.readUtf8().contains("\"user_id\":\"u1\""))

            val removeFavorite = server.takeRequest()
            assertEquals("DELETE", removeFavorite.method)
            assertEquals("eq.s1", removeFavorite.requestUrl?.queryParameter("song_id"))

            val delete = server.takeRequest()
            assertEquals("DELETE", delete.method)
            assertEquals("eq.p1", delete.requestUrl?.queryParameter("id"))
            assertEquals(7, server.requestCount)
        }
    }

    @Test
    fun renamingPlaylistPatchesOnlyNameForOwnerAndReturnsPersistedRow() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""[{"id":"p1","user_id":"u1","name":"Road Mix"}]"""))
            val repository = repository(server)

            val updated = repository.updatePlaylist("p1", "  Road Mix  ")
            val request = server.takeRequest()

            assertEquals("Road Mix", updated.name)
            assertEquals("PATCH", request.method)
            assertEquals("/rest/v1/playlists", request.requestUrl?.encodedPath)
            assertEquals("eq.p1", request.requestUrl?.queryParameter("id"))
            assertEquals("Bearer owner-token", request.getHeader("Authorization"))
            assertEquals("return=representation", request.getHeader("Prefer"))
            assertEquals("{\"name\":\"Road Mix\"}", request.body.readUtf8())
        }
    }

    private fun repository(server: MockWebServer): SupabaseCatalogRepository {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(TEST_JSON.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SupabaseCatalogApi::class.java)
        return SupabaseCatalogRepository(
            api,
            OwnerSessionManager(),
            SupabaseConfig("https://project.supabase.co", "sb_publishable_fixture"),
        )
    }

    private fun playlist(id: String) = com.example.melody.data.remote.catalog.dto.PlaylistDto(
        id = id,
        userId = "u1",
        name = "Mix",
    )

    private class OwnerSessionManager : AuthSessionManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
        override suspend fun restoreSession() = Unit
        override suspend fun persistLoginSession(session: AuthSession) = Unit
        override suspend fun getValidAccessToken() = "owner-token"
        override suspend fun refreshAccessToken(): String? = null
        override suspend fun endLocalSession() = Unit
    }

    private companion object {
        val TEST_JSON = Json { ignoreUnknownKeys = true }
    }
}
