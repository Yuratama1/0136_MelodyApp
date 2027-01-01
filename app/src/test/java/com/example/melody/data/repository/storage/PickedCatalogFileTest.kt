package com.example.melody.data.repository.storage

import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PickedCatalogFileTest {
    @Test fun pickerStreamIsCopiedAsNonZeroBytesWithinLimit() {
        val file = Files.createTempFile("picker", ".mp3").toFile()
        try {
            val count = PickedCatalogFile.copyPickerStream(
                ByteArrayInputStream(byteArrayOf(1, 2, 3)), file, 20L,
            )
            assertEquals(3L, count)
            assertEquals(listOf<Byte>(1, 2, 3), file.readBytes().toList())
        } finally {
            file.delete()
        }
    }

    @Test fun emptyPickerStreamIsRejectedBeforeMultipart() {
        val file = Files.createTempFile("picker-empty", ".mp3").toFile()
        try {
            assertThrows(IllegalArgumentException::class.java) {
                PickedCatalogFile.copyPickerStream(ByteArrayInputStream(ByteArray(0)), file, 20L)
            }
            assertTrue(!file.readBytes().isNotEmpty())
        } finally {
            file.delete()
        }
    }
}
