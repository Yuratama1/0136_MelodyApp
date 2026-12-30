package com.example.melody.feature.auth

/** Mirrors the server provisioning rule: trim edge whitespace, count Unicode code points, reject controls. */
object DisplayNameValidator {
    fun validate(value: String): String? {
        val normalized = value.trim()
        val codePointCount = normalized.codePointCount(0, normalized.length)
        if (codePointCount !in MIN_CODE_POINTS..MAX_CODE_POINTS) return LENGTH_ERROR
        var offset = 0
        while (offset < normalized.length) {
            val codePoint = normalized.codePointAt(offset)
            if (Character.isISOControl(codePoint)) return CONTROL_ERROR
            offset += Character.charCount(codePoint)
        }
        return null
    }

    const val LENGTH_ERROR = "Nama tampilan harus terdiri dari 3–50 karakter setelah spasi tepi dipangkas."
    const val CONTROL_ERROR = "Nama tampilan tidak boleh berisi tab atau karakter kontrol di tengah nama."
    private const val MIN_CODE_POINTS = 3
    private const val MAX_CODE_POINTS = 50
}
