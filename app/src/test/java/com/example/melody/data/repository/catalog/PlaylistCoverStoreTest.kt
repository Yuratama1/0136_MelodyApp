package com.example.melody.data.repository.catalog

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCoverStoreTest {
    private val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3, 4)

    @Test fun copiesCoverIntoPrivatePlaylistScopedPathAndKeepsPriorFile() {
        val root = Files.createTempDirectory("melody-cover-test").toFile()
        val store = PlaylistCoverStore(root, PlaylistCoverDecoder { true })
        val playlistId = "ee73c123-68ae-4d2f-a9d8-092b3e183701"
        val prior = File(root, "$playlistId/old.png").apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(7)) }

        val path = store.copyCover(playlistId, "image/png") { ByteArrayInputStream(pngHeader) }

        assertTrue(path.startsWith(File(root, playlistId).canonicalPath + File.separator))
        assertTrue(path.endsWith(".png"))
        assertArrayEquals(pngHeader, File(path).readBytes())
        assertNotNull(store.existingLocalFile(path))
        assertTrue("existing local cover must not be deleted", prior.isFile)
    }

    @Test fun rejectsUnknownOrMimeMismatchedContent() {
        val root = Files.createTempDirectory("melody-cover-test").toFile()
        val store = PlaylistCoverStore(root, PlaylistCoverDecoder { true })
        val playlistId = "ee73c123-68ae-4d2f-a9d8-092b3e183701"
        org.junit.Assert.assertThrows(InvalidPlaylistCoverException::class.java) {
            store.copyCover(playlistId, "image/png") { ByteArrayInputStream("not an image".toByteArray()) }
        }
        org.junit.Assert.assertThrows(InvalidPlaylistCoverException::class.java) {
            store.copyCover(playlistId, "image/jpeg") { ByteArrayInputStream(pngHeader) }
        }
    }

    @Test fun rejectsOversizedAndUndecodableContent() {
        val root = Files.createTempDirectory("melody-cover-test").toFile()
        val playlistId = "ee73c123-68ae-4d2f-a9d8-092b3e183701"
        val store = PlaylistCoverStore(root, PlaylistCoverDecoder { false })
        org.junit.Assert.assertThrows(InvalidPlaylistCoverException::class.java) {
            store.copyCover(playlistId, "image/png") { ByteArrayInputStream(pngHeader) }
        }
        val sizeStore = PlaylistCoverStore(Files.createTempDirectory("melody-cover-size").toFile(), PlaylistCoverDecoder { true })
        val tooLarge = ByteArray(5 * 1024 * 1024 + 1)
        org.junit.Assert.assertThrows(InvalidPlaylistCoverException::class.java) {
            sizeStore.copyCover(playlistId, "image/png") { ByteArrayInputStream(tooLarge) }
        }
    }

    @Test fun refusesUnsafePlaylistIdentityAndReportsMissingCover() {
        val store = PlaylistCoverStore(Files.createTempDirectory("melody-cover-test").toFile(), PlaylistCoverDecoder { true })
        org.junit.Assert.assertThrows(InvalidPlaylistCoverException::class.java) {
            store.copyCover("../other", "image/png") { ByteArrayInputStream(pngHeader) }
        }
        assertEquals(null, store.existingLocalFile("/outside/path.png"))
    }
}
