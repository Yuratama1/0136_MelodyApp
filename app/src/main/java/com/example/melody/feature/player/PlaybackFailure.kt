package com.example.melody.feature.player

import java.io.IOException
import retrofit2.HttpException

data class PlaybackFailure(val code: String, val message: String)

/** Produces UI/log-safe playback failures without forwarding exception messages or URLs. */
object PlaybackFailureClassifier {
    fun fromRequest(error: Throwable): PlaybackFailure {
        val http = error.findCause<HttpException>()
        if (http != null) return when (http.code()) {
            401, 403 -> PlaybackFailure("authorization", "Sesi pemutaran tidak dapat diotorisasi. Login kembali lalu coba lagi.")
            404 -> PlaybackFailure("audio_reference_missing", "File audio katalog tidak ditemukan. Minta Admin memeriksa file lagu.")
            in 500..599 -> PlaybackFailure("backend_unavailable", "Layanan pemutaran sedang bermasalah. Coba lagi nanti.")
            else -> PlaybackFailure("http_${http.code()}", "Permintaan audio gagal (HTTP ${http.code()}).")
        }
        if (error.findCause<IOException>() != null) {
            return PlaybackFailure("network", "Koneksi ke layanan pemutaran gagal. Periksa jaringan lalu coba lagi.")
        }
        return PlaybackFailure("audio_url_invalid", "Alamat audio tidak valid atau respons backend tidak lengkap.")
    }

    fun fromMedia3(errorCodeName: String): PlaybackFailure = when {
        "DECODING" in errorCodeName || "PARSING" in errorCodeName || "MALFORMED" in errorCodeName ->
            PlaybackFailure("media_format", "Format atau isi file audio tidak dapat diputar di perangkat ini.")
        "BAD_HTTP_STATUS" in errorCodeName || "CONNECTION" in errorCodeName || "TIMEOUT" in errorCodeName ->
            PlaybackFailure("audio_transport", "File audio gagal dimuat dari Storage. Coba lagi.")
        else -> PlaybackFailure("media3_error", "Media3 gagal memuat atau memutar file audio.")
    }

    private inline fun <reified T : Throwable> Throwable.findCause(): T? {
        var current: Throwable? = this
        val visited = mutableSetOf<Throwable>()
        while (current != null && visited.add(current)) {
            if (current is T) return current
            current = current.cause
        }
        return null
    }
}
