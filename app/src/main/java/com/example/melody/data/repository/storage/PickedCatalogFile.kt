package com.example.melody.data.repository.storage

import android.content.ContentResolver
import android.net.Uri
import java.io.Closeable
import java.io.File
import java.io.InputStream

/** A picker-backed file copied into private cache before OkHttp starts reading it. */
class PickedCatalogFile private constructor(
    val file: File,
    val mimeType: String,
) : Closeable {
    override fun close() {
        file.delete()
    }

    companion object {
        private const val MIB = 1024L * 1024L

        fun fromUri(
            resolver: ContentResolver,
            uri: Uri,
            kind: CatalogFileKind,
            cacheDir: File,
        ): PickedCatalogFile {
            val mime = resolver.getType(uri)
                ?.substringBefore(';')
                ?.lowercase()
                ?.replace("audio/x-wav", "audio/wav")
                ?: throw IllegalArgumentException("Jenis media tidak diketahui.")
            val extension = allowedExtensions(kind, mime)
                ?: throw IllegalArgumentException("Jenis media tidak didukung.")
            val limit = when (kind) {
                CatalogFileKind.AUDIO -> if (mime == "audio/mpeg") 20L * MIB else 50L * MIB
                CatalogFileKind.ALBUM_ARTWORK, CatalogFileKind.ARTIST_IMAGE -> 5L * MIB
            }
            val temp = File.createTempFile("melody-upload-", ".${extension}", cacheDir)
            try {
                val input = resolver.openInputStream(uri)
                    ?: throw IllegalArgumentException("File yang dipilih tidak dapat dibaca.")
                input.use { source ->
                    copyPickerStream(source, temp, limit)
                }
                require(temp.isFile && temp.length() > 0L) { "File yang dipilih kosong." }
                return PickedCatalogFile(temp, mime)
            } catch (error: Exception) {
                temp.delete()
                throw error
            }
        }

        internal fun copyPickerStream(source: InputStream, target: File, limit: Long): Long {
            target.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    if (total > limit) {
                        throw IllegalArgumentException("File melebihi batas ${limit / MIB} MiB.")
                    }
                    output.write(buffer, 0, read)
                }
                require(total > 0L) { "File yang dipilih kosong." }
                return total
            }
        }

        private fun allowedExtensions(kind: CatalogFileKind, mime: String): String? = when (kind) {
            CatalogFileKind.AUDIO -> when (mime) {
                "audio/mpeg" -> "mp3"
                "audio/wav" -> "wav"
                else -> null
            }
            CatalogFileKind.ALBUM_ARTWORK, CatalogFileKind.ARTIST_IMAGE -> when (mime) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> null
            }
        }
    }
}
