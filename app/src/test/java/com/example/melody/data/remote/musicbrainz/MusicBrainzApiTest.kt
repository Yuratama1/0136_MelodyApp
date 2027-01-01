package com.example.melody.data.remote.musicbrainz

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class MusicBrainzApiTest {
    @Test fun sendsAuthenticatedSearchAndLoadsOwnedJobResult() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"status":"queued","job_id":"01234567-89ab-cdef-0123-456789abcdef"}"""))
            server.enqueue(MockResponse().setBody("""{"status":"completed","job_id":"01234567-89ab-cdef-0123-456789abcdef","result":{"artists":[{"id":"mbid-1","name":"Demo Artist"}]}}"""))
            val api = Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
                .build().create(MusicBrainzApi::class.java)

            val queued = api.search("Bearer fixture-access", MusicBrainzSearchRequest("artist", "Demo Artist"))
            val request = server.takeRequest()
            assertEquals("/functions/v1/musicbrainz-search", request.path)
            assertEquals("Bearer fixture-access", request.getHeader("Authorization"))
            assertEquals("""{"entity_type":"artist","query":"Demo Artist"}""", request.body.readUtf8())
            assertEquals("queued", queued.status)

            val completed = api.result("Bearer fixture-access", queued.jobId!!)
            val resultRequest = server.takeRequest()
            assertTrue(resultRequest.path!!.startsWith("/functions/v1/musicbrainz-result?job_id="))
            assertEquals("Bearer fixture-access", resultRequest.getHeader("Authorization"))
            assertEquals("completed", completed.status)
            val artists = (completed.result as JsonObject)["artists"] as JsonArray
            assertEquals("Demo Artist", (artists[0] as JsonObject)["name"]!!.jsonPrimitive.content)
        }
    }
}
