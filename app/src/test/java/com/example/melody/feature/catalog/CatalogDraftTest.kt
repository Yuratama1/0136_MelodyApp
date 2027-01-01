package com.example.melody.feature.catalog

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CatalogDraftTest {
    private val id="01234567-89ab-cdef-0123-456789abcdef"
    private val row=Json.parseToJsonElement("""{"id":"$id","name":"Artis","title":"Judul","date":"2020-02","length":2345,"audio_path":"fake"}""").jsonObject
    @Test fun artistOnlyMapsName() {
        assertEquals(CatalogDraft("artist",label="Artis"),candidateDraft("artist",row))
    }
    @Test fun releaseRequiresLocalArtist() {
        val d=candidateDraft("release",row)!!
        assertEquals(CatalogDraft("album",label="Judul",year="2020"),d)
        assertThrows(IllegalArgumentException::class.java){d.metadata(false,true)}
    }
    @Test fun recordingNeedsConfirmationAndAudio() {
        val d=candidateDraft("recording",row)!!.copy(artist=id)
        assertNull(d.path)
        assertThrows(IllegalArgumentException::class.java){d.metadata(true,false)}
        assertThrows(IllegalArgumentException::class.java){d.metadata(false,true)}
        val body=d.metadata(true,true)
        assertEquals(id,body["mbid"]!!.jsonPrimitive.content)
        assertEquals(2345,body["duration"]!!.jsonPrimitive.int)
        assertFalse("audio_path" in body)
    }
}
