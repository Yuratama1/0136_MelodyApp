package com.example.melody.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KtorConfigTest {
    @Test fun acceptsHttpsAndNormalizesTrailingSlash() {
        val config = KtorConfig("https://api.example.test")
        assertTrue(config.isConfigured)
        assertEquals("https://api.example.test/", config.requireBaseUrl())
    }

    @Test fun rejectsMissingHttpAndEmbeddedCredentials() {
        assertFalse(KtorConfig("").isConfigured)
        assertFalse(KtorConfig("http://api.example.test").isConfigured)
        assertFalse(KtorConfig("https://user:pass@api.example.test").isConfigured)
        assertNull(KtorConfig("https://api.example.test").validationError())
    }
}
