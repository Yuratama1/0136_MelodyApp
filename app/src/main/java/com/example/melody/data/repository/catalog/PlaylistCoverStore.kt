package com.example.melody.data.repository.catalog

import android.content.ContentResolver
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

fun interface PlaylistCoverDecoder {
    fun isDecodable(file: File): Boolean
}

class AndroidPlaylistCoverDecoder : PlaylistCoverDecoder {
    override fun isDecodable(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        if (bounds.outWidth.toLong() * bounds.outHeight.toLong() > MAX_IMAGE_PIXELS) return false
        var sample = 1
        while ((bounds.outWidth / sample).toLong() * (bounds.outHeight / sample).toLong() > DECODE_PIXEL_BUDGET) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return false
        decoded.recycle()
        return true
    }

    private companion object {
        const val MAX_IMAGE_PIXELS = 16_000_000L
        const val DECODE_PIXEL_BUDGET = 1_000_000L
    }
}

class PlaylistCoverStore internal constructor(
    private val root: File,
    private val decoder: PlaylistCoverDecoder,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        File(context.filesDir, PLAYLIST_COVERS_DIRECTORY).canonicalFile,
        AndroidPlaylistCoverDecoder(),
    )

    fun copySelectedCover(
        playlistId: String,
        uri: Uri,
        resolver: ContentResolver,
    ): String = copyCover(playlistId, resolver.getType(uri)) {
        resolver.openInputStream(uri)
    }

    internal fun copyCover(playlistId: String, declaredMimeType: String?, openInput: () -> java.io.InputStream?): String {
        val safePlaylistId = try { UUID.fromString(playlistId).toString() } catch (_: Exception) {
            throw InvalidPlaylistCoverException("Playlist tidak valid.")
        }
        if (!root.exists() && !root.mkdirs()) throw IOException("Penyimpanan cover tidak tersedia.")
        val rootPath = root.canonicalPath + File.separator
        val temp = File(root, ".pending-${UUID.randomUUID()}")
        try {
            val source = openInput() ?: throw InvalidPlaylistCoverException("File gambar tidak dapat dibuka.")
            source.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_COVER_BYTES) throw InvalidPlaylistCoverException("Ukuran cover melebihi 5 MiB.")
                        output.write(buffer, 0, count)
                    }
                }
            }
            val header = temp.inputStream().use { input ->
                val bytes = ByteArray(12)
                var copied = 0
                while (copied < bytes.size) {
                    val count = input.read(bytes, copied, bytes.size - copied)
                    if (count < 0) break
                    copied += count
                }
                bytes.copyOf(copied)
            }
            val detected = detectImage(header) ?: throw InvalidPlaylistCoverException("Cover harus PNG, JPEG, atau WebP.")
            val declared = declaredMimeType?.substringBefore(';')?.lowercase()
            if (declared != null && declared != detected.mime) throw InvalidPlaylistCoverException("Jenis file tidak sesuai dengan isi gambar.")
            if (!decoder.isDecodable(temp)) throw InvalidPlaylistCoverException("File gambar rusak atau tidak didukung.")

            val destinationDirectory = File(root, safePlaylistId).canonicalFile
            if (!destinationDirectory.canonicalPath.startsWith(rootPath) && destinationDirectory.canonicalPath != root.canonicalPath) {
                throw InvalidPlaylistCoverException("Lokasi cover tidak aman.")
            }
            if (!destinationDirectory.exists() && !destinationDirectory.mkdirs()) throw IOException("Folder cover tidak dapat dibuat.")
            val destination = File(destinationDirectory, "${UUID.randomUUID()}.${detected.extension}").canonicalFile
            if (!destination.canonicalPath.startsWith(rootPath)) throw InvalidPlaylistCoverException("Lokasi cover tidak aman.")
            if (!temp.renameTo(destination)) throw IOException("Cover tidak dapat disimpan.")
            return destination.absolutePath
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun existingLocalFile(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(path).canonicalFile
        val rootPrefix = root.canonicalPath + File.separator
        return file.takeIf { it.canonicalPath.startsWith(rootPrefix) && it.isFile }
    }

    private fun detectImage(header: ByteArray): DetectedImage? = when {
        header.size >= 8 && header.take(8).toByteArray().contentEquals(PNG_SIGNATURE) -> DetectedImage("image/png", "png")
        header.size >= 3 && header[0] == 0xff.toByte() && header[1] == 0xd8.toByte() && header[2] == 0xff.toByte() -> DetectedImage("image/jpeg", "jpg")
        header.size >= 12 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" && String(header, 8, 4, Charsets.US_ASCII) == "WEBP" -> DetectedImage("image/webp", "webp")
        else -> null
    }

    private data class DetectedImage(val mime: String, val extension: String)

    private companion object {
        const val PLAYLIST_COVERS_DIRECTORY = "playlist-covers"
        const val MAX_COVER_BYTES = 5L * 1024L * 1024L
        const val COPY_BUFFER_BYTES = 64 * 1024
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    }
}

class InvalidPlaylistCoverException(message: String) : IllegalArgumentException(message)
