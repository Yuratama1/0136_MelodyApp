package com.example.melody.feature.player

import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class PlaybackFailureClassifierTest {
    @Test fun mapsHttpAndNetworkFailuresToSafeActions() {
        val missing = PlaybackFailureClassifier.fromRequest(
            HttpException(Response.error<Unit>(404, "private backend body".toResponseBody())),
        )
        assertEquals("audio_reference_missing", missing.code)
        assertTrue(missing.message.contains("File audio"))
        assertFalse(missing.message.contains("private backend body"))

        assertEquals("network", PlaybackFailureClassifier.fromRequest(IOException("signed URL secret")).code)
    }

    @Test fun mapsMediaFormatErrorsWithoutUsingRawPlayerMessage() {
        val failure = PlaybackFailureClassifier.fromMedia3("ERROR_CODE_DECODING_FAILED")
        assertEquals("media_format", failure.code)
        assertFalse(failure.message.contains("ERROR_CODE"))
    }
}
