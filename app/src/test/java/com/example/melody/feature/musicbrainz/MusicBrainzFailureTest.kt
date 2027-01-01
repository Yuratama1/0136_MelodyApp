package com.example.melody.feature.musicbrainz

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class MusicBrainzFailureTest {
    @Test fun reports404AsSupabaseEndpointFailureWithoutLeakingBody() {
        val failure = MusicBrainzFailure.from(
            HttpException(Response.error<Unit>(404, "private query body".toResponseBody())),
        )
        assertEquals("search_route_not_found", failure.code)
        assertEquals(
            "job_or_result_route_not_found",
            MusicBrainzFailure.from(
                HttpException(Response.error<Unit>(404, "hidden result".toResponseBody())),
                "result_poll",
            ).code,
        )
        assertFalse(failure.message.contains("private query body"))
        assertEquals("network", MusicBrainzFailure.from(java.io.IOException("url")).code)
    }
}
