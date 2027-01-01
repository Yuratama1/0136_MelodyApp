package com.example.melody.core.config

import java.net.URI

data class KtorConfig(val baseUrl: String, val localDebug: Boolean = false) {
    val isConfigured: Boolean get() = validationError() == null

    fun validationError(): String? {
        if (baseUrl.isBlank()) return "Ktor backend URL belum dikonfigurasi. Isi ktor.url di local.properties."
        val uri = try { URI(baseUrl.trim()) } catch (_: Exception) { return INVALID_URL_MESSAGE }
        if (!uri.isAbsolute || uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
            return INVALID_URL_MESSAGE
        }
        if (localDebug && uri.toString().removeSuffix("/") in setOf("http://10.0.2.2:8080", "http://127.0.0.1:8080")) return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return "Ktor backend harus menggunakan HTTPS."
        return null
    }

    fun requireBaseUrl(): String {
        val error = validationError()
        check(error == null) { error ?: INVALID_URL_MESSAGE }
        val value = baseUrl.trim()
        return if (value.endsWith('/')) value else "$value/"
    }

    private companion object { const val INVALID_URL_MESSAGE = "Ktor backend URL tidak valid." }
}
