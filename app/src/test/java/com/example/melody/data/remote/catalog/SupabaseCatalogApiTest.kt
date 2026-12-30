package com.example.melody.data.remote.catalog

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType

class SupabaseCatalogApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: SupabaseCatalogApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(TEST_JSON.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SupabaseCatalogApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun catalogReadUsesAuthenticatedPostgrestRequest() {
        server.enqueue(
            MockResponse().setBody(
                """[{"id":"song-1","title":"Mélody","artist_id":"artist-1","duration":180000,"audio_path":"audio/song.mp3"}]""",
            ),
        )

        val songs = kotlinx.coroutines.runBlocking {
            api.songs("Bearer test-access-token", titleFilter = "ilike.*Mélody*")
        }

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertTrue(request.path.orEmpty().startsWith("/rest/v1/songs?"))
        assertEquals("Bearer test-access-token", request.getHeader("Authorization"))
        assertEquals("ilike.*Mélody*", request.requestUrl?.queryParameter("title"))
        assertEquals("Mélody", songs.single().title)
        assertEquals(180000, songs.single().duration)
    }

    @Test
    fun profileUpdateSendsOnlyApprovedDisplayNameField() {
        server.enqueue(
            MockResponse().setBody(
                """[{"id":"user-1","display_name":"New Name","role":"user"}]""",
            ),
        )

        val profile = kotlinx.coroutines.runBlocking {
            api.updateProfile(
                authorization = "Bearer test-access-token",
                idFilter = "eq.user-1",
                body = mapOf("display_name" to "New Name"),
            ).single()
        }

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("Bearer test-access-token", request.getHeader("Authorization"))
        assertEquals("eq.user-1", request.requestUrl?.queryParameter("id"))
        assertEquals("{\"display_name\":\"New Name\"}", request.body.readUtf8())
        assertEquals("user-1", profile.id)
        assertEquals("user", profile.role)
    }

    private companion object {
        val TEST_JSON = Json { ignoreUnknownKeys = true }
    }
}
