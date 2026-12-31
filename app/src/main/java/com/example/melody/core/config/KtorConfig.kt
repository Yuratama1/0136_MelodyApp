package com.example.melody.core.config

import java.net.URI

data class KtorConfig(val baseUrl: String) {
    val isConfigured: Boolean get() = validationError() == null

    fun validationError(): String? {
        if (baseUrl.isBlank()) return "Ktor backend URL belum dikonfigurasi. Isi ktor.url di local.properties."
        val uri = try { URI(baseUrl.trim()) } catch (_: Exception) { return INVALID_URL_MESSAGE }
        if (!uri.isAbsolute || uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
            return INVALID_URL_MESSAGE
        }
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
