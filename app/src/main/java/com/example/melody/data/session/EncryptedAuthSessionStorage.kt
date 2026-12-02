package com.example.melody.data.session

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EncryptedAuthSessionStorage(
    private val sessionFile: File,
    private val codec: AuthSessionCodec,
) : AuthSessionStorage {
    override suspend fun read(): AuthSession? = withContext(Dispatchers.IO) {
        if (cleanupMarker().exists()) throw SessionCleanupPendingException()
        if (!sessionFile.exists()) return@withContext null
        try {
            codec.decode(sessionFile.readBytes())
        } catch (exception: SessionDataCorruptionException) {
            throw exception
        } catch (exception: IOException) {
            throw SessionStorageException(exception)
        }
    }

    override suspend fun write(session: AuthSession) = withContext(Dispatchers.IO) {
        if (cleanupMarker().exists()) throw SessionCleanupPendingException()
        val directory = sessionFile.parentFile ?: throw SessionStorageException(IllegalStateException("Missing storage directory."))
        if (!directory.exists() && !directory.mkdirs()) {
            throw SessionStorageException(IOException("Could not create internal session directory."))
        }

        val temporaryFile = File(directory, "${sessionFile.name}.tmp")
        try {
            val encryptedData = codec.encode(session)
            FileOutputStream(temporaryFile).use { output ->
                output.write(encryptedData)
                output.fd.sync()
            }
            if (!temporaryFile.renameTo(sessionFile)) {
                throw IOException("Could not atomically replace encrypted session file.")
            }
        } catch (exception: SessionCryptoException) {
            throw SessionStorageException(exception)
        } catch (exception: IOException) {
            throw SessionStorageException(exception)
        } finally {
            if (temporaryFile.exists()) temporaryFile.delete()
        }
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        val directory = sessionFile.parentFile ?: throw SessionStorageException(IllegalStateException("Missing storage directory."))
        val temporaryFile = File(directory, "${sessionFile.name}.tmp")
        if (sessionFile.exists() && !sessionFile.delete()) {
            throw SessionStorageException(IOException("Could not remove encrypted session file."))
        }
        if (temporaryFile.exists() && !temporaryFile.delete()) {
            throw SessionStorageException(IOException("Could not remove temporary session file."))
        }
    }

    override suspend fun isCleanupPending(): Boolean = withContext(Dispatchers.IO) {
        cleanupMarker().exists()
    }

    override suspend fun markCleanupPending() = withContext(Dispatchers.IO) {
        val directory = sessionFile.parentFile ?: throw SessionStorageException(IllegalStateException("Missing storage directory."))
        if (!directory.exists() && !directory.mkdirs()) {
            throw SessionStorageException(IOException("Could not create session cleanup marker directory."))
        }
        val marker = cleanupMarker()
        if (marker.exists()) return@withContext

        val temporaryMarker = File(directory, "${marker.name}.tmp")
        try {
            FileOutputStream(temporaryMarker).use { output ->
                output.write(CLEANUP_MARKER_CONTENT)
                output.fd.sync()
            }
            if (!temporaryMarker.renameTo(marker)) {
                throw IOException("Could not atomically persist the session cleanup marker.")
            }
        } catch (exception: IOException) {
            throw SessionStorageException(exception)
        } finally {
            if (temporaryMarker.exists()) temporaryMarker.delete()
        }
    }

    override suspend fun clearCleanupPending() = withContext(Dispatchers.IO) {
        val marker = cleanupMarker()
        if (marker.exists() && !marker.delete()) {
            throw SessionStorageException(IOException("Could not remove the session cleanup marker."))
        }
    }

    override suspend fun invalidateSessionKey() = withContext(Dispatchers.IO) {
        try {
            codec.invalidateKey()
        } catch (exception: Exception) {
            throw SessionStorageException(exception)
        }
    }

    private fun cleanupMarker(): File {
        val directory = sessionFile.parentFile ?: throw SessionStorageException(IllegalStateException("Missing storage directory."))
        return File(directory, "${sessionFile.name}.cleanup-pending")
    }

    private companion object {
        val CLEANUP_MARKER_CONTENT = "melody-session-cleanup-v1".toByteArray(Charsets.US_ASCII)
    }
}

class SessionCleanupPendingException : Exception("A local session cleanup is still pending.")
