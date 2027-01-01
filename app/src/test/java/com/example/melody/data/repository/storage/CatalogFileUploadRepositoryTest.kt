package com.example.melody.data.repository.storage

import com.example.melody.data.remote.storage.CatalogFileApi
import com.example.melody.data.session.AuthSession
import com.example.melody.data.session.AuthSessionManager
import com.example.melody.data.session.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.io.RandomAccessFile
import java.io.IOException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class CatalogFileUploadRepositoryTest {
    @Test fun adminUploadSendsRawBytesExpectedPathFilenameMimeAndBearerAfter401Refresh() = runBlocking {
        MockWebServer().use { server ->
            var count = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    count++
                    return if (count == 1) MockResponse().setResponseCode(401)
                    else MockResponse().setBody("""{"operation_id":"op-1","bucket":"catalog-audio","object_path":"song-id/new-id.mp3","previous_path":"old.mp3"}""")
                }
            }
            val sessions = FakeSessions()
            val repo = CatalogFileUploadRepository(api(server), sessions)
            val file = kotlin.io.path.createTempFile("catalog-audio", ".mp3").toFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
            try {
                val result = repo.upload(CatalogFileKind.AUDIO, "song-id", file, "audio/mpeg", "old.mp3")
                val first = server.takeRequest()
                val second = server.takeRequest()
                assertEquals("Bearer expired-token", first.getHeader("Authorization"))
                assertEquals("Bearer refreshed-token", second.getHeader("Authorization"))
                assertEquals("old.mp3", second.getHeader("X-Expected-Path"))
                assertEquals(file.name, second.getHeader("X-File-Name"))
                assertEquals("audio/mpeg", second.getHeader("Content-Type"))
                assertEquals("/api/v1/catalog-files/audio/song-id", second.path)
                assertEquals(byteArrayOf(1, 2, 3).toList(), second.body.readByteArray().toList())
                assertEquals("song-id/new-id.mp3", result.objectPath)
                assertEquals(1, sessions.refreshCalls)
            } finally { file.delete() }
        }
    }

    @Test fun replacementConflictIsReturnedWithoutRetryOrLocalDelete() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error":"reference_conflict"}"""))
            val repo = CatalogFileUploadRepository(api(server), FakeSessions())
            val file = kotlin.io.path.createTempFile("cover", ".jpg").toFile().apply { writeBytes(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())) }
            try {
                val error = assertThrows(retrofit2.HttpException::class.java) {
                    runBlocking { repo.upload(CatalogFileKind.ALBUM_ARTWORK, "album-id", file, "image/jpeg", "old/path.jpg") }
                }
                assertEquals(409, error.code())
                assertTrue(file.isFile)
                assertEquals(1, server.requestCount)
            } finally { file.delete() }
        }
    }

    @Test fun rejectsWrongMimeExtensionAndOversizedMediaBeforeNetwork() {
        MockWebServer().use { server ->
            val repo = CatalogFileUploadRepository(api(server), FakeSessions())
            val wrong = kotlin.io.path.createTempFile("cover", ".png").toFile().apply { writeBytes(byteArrayOf(1)) }
            val oversized = kotlin.io.path.createTempFile("audio", ".mp3").toFile().apply {
                RandomAccessFile(this, "rw").use { it.setLength(20L * 1024 * 1024 + 1) }
            }
            try {
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { repo.upload(CatalogFileKind.ALBUM_ARTWORK, "album-id", wrong, "image/jpeg", null) }
                }
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { repo.upload(CatalogFileKind.AUDIO, "song-id", oversized, "audio/mpeg", null) }
                }
                assertEquals(0, server.requestCount)
            } finally { wrong.delete(); oversized.delete() }
        }
    }

    @Test fun interruptedUploadSurfacesNetworkFailureAndRetainsSourceFile() = runBlocking {
        val server = MockWebServer()
        server.start()
        val api = api(server)
        server.shutdown()
        val repository = CatalogFileUploadRepository(api, FakeSessions())
        val file = kotlin.io.path.createTempFile("catalog", ".wav").toFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            assertThrows(IOException::class.java) {
                runBlocking { repository.upload(CatalogFileKind.AUDIO, "song-id", file, "audio/wav", null) }
            }
            assertTrue(file.isFile)
        } finally { file.delete() }
    }

    @Test fun multipartCreateUsesBearerAndServerPath() = runBlocking {
        MockWebServer().use { server ->
            val repo = CatalogFileUploadRepository(api(server),FakeSessions())
            val file = kotlin.io.path.createTempFile("demo",".png").toFile()
            try {
                file.writeBytes(byteArrayOf('A'.code.toByte(),'B'.code.toByte(),'C'.code.toByte()))
                server.enqueue(MockResponse().setBody("""{"id":"row","path":"row/file.png"}"""))
                val metadata=Json.parseToJsonElement("""{"kind":"artist","label":"Nama"}""") as kotlinx.serialization.json.JsonObject
                repo.create(metadata,CatalogFileKind.ARTIST_IMAGE,file,"image/png")
                val request=server.takeRequest()
                assertEquals("/api/v1/admin/catalog",request.path)
                assertEquals("Bearer expired-token",request.getHeader("Authorization"))
                val body=request.body.readByteArray()
                val bodyText=body.toString(Charsets.ISO_8859_1)
                assertTrue(bodyText.contains(metadata.toString()))
                assertTrue(bodyText.contains("filename="))
                assertTrue(bodyText.contains("ABC"))
                server.enqueue(MockResponse().setBody("""{"id":"row","path":null}"""))
                repo.create(metadata,null,null,null)
                assertTrue(!server.takeRequest().body.readUtf8().contains("filename="))
            } finally { file.delete() }
        }
    }

    private fun api(server: MockWebServer): CatalogFileApi = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
        .build().create(CatalogFileApi::class.java)

    private class FakeSessions : AuthSessionManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
        var refreshCalls = 0
        override suspend fun restoreSession() = Unit
        override suspend fun persistLoginSession(session: AuthSession) = Unit
        override suspend fun getValidAccessToken(): String = "expired-token"
        override suspend fun refreshAccessToken(): String { refreshCalls++; return "refreshed-token" }
        override suspend fun endLocalSession() = Unit
    }
}
