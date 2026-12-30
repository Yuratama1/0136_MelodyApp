package com.example.melody.feature.auth

object RegistrationValidator {
    fun validate(displayName: String, email: String, password: String, confirmPassword: String): String? = when {
        displayName.isBlank() -> DISPLAY_NAME_REQUIRED
        !isValidDisplayName(displayName) -> DISPLAY_NAME_INVALID
        email.isBlank() -> EMAIL_REQUIRED
        !EMAIL_PATTERN.matches(email.trim()) -> EMAIL_INVALID
        password.isBlank() -> PASSWORD_REQUIRED
        password.length < MIN_PASSWORD_LENGTH -> PASSWORD_TOO_SHORT
        confirmPassword.isBlank() -> CONFIRM_PASSWORD_REQUIRED
        confirmPassword != password -> PASSWORDS_DO_NOT_MATCH
        else -> null
    }

    /**
     * D-16: 3–50 Unicode code points after trimming. Accept letters, numbers,
     * whitespace and commonly used name punctuation.
     */
    internal fun isValidDisplayName(value: String): Boolean {
        val normalized = value.trim()
        val codePointCount = normalized.codePointCount(0, normalized.length)
        if (codePointCount !in MIN_DISPLAY_NAME_LENGTH..MAX_DISPLAY_NAME_LENGTH) return false

        var offset = 0
        while (offset < normalized.length) {
            val codePoint = normalized.codePointAt(offset)
            val allowed = Character.isLetterOrDigit(codePoint) ||
                Character.isWhitespace(codePoint) ||
                codePoint in COMMON_NAME_PUNCTUATION
            if (!allowed) return false
            offset += Character.charCount(codePoint)
        }
        return true
    }

    private val EMAIL_PATTERN = Regex("^[^\\\\s@]+@[^\\\\s@]+\\\\.[^\\\\s@]{2,}$")
    private val COMMON_NAME_PUNCTUATION = setOf(
        '\'', '’', '-', '‐', '‑', '.', ',', '_', '(', ')',
    ).map(Char::code).toSet()

    private const val MIN_DISPLAY_NAME_LENGTH = 3
    private const val MAX_DISPLAY_NAME_LENGTH = 50
    private const val MIN_PASSWORD_LENGTH = 8

    const val DISPLAY_NAME_REQUIRED = "Nama tampilan wajib diisi."
    const val DISPLAY_NAME_INVALID = "Nama tampilan harus 3–50 karakter dan hanya menggunakan huruf, angka, spasi, atau tanda baca umum."
    const val EMAIL_REQUIRED = "Email wajib diisi."
    const val EMAIL_INVALID = "Masukkan alamat email yang valid."
    const val PASSWORD_REQUIRED = "Password wajib diisi."
    const val PASSWORD_TOO_SHORT = "Password minimal 8 karakter."
    const val CONFIRM_PASSWORD_REQUIRED = "Konfirmasi password wajib diisi."
    const val PASSWORDS_DO_NOT_MATCH = "Password dan konfirmasi password tidak sama."
}
