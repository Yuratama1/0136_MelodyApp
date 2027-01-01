package com.example.melody.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KtorConfigTest {
    @Test fun permitsOnlyEmulatorAndUsbOriginsInDebug() {
        val origin = "http://10.0.2.2:8080"
        assertFalse(KtorConfig(origin).isConfigured)
        assertEquals("$origin/", KtorConfig(origin, true).requireBaseUrl())
        val usb = "http://127.0.0.1:8080/"
        assertFalse(KtorConfig(usb).isConfigured)
        assertEquals(usb, KtorConfig(usb, true).requireBaseUrl())
        listOf("http://127.0.0.1:8081", "${usb}api", "http://127.0.0.1.example.com:8080", "http://10.0.2.2:8081", "$origin/api",
            "$origin?x", "http://10.0.2.2.example.test:8080").forEach {
            assertFalse(it, KtorConfig(it, true).isConfigured)
        }
    }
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
