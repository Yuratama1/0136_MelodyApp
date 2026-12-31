package com.example.melody.feature.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistCoverPickerResultTest {
    @Test fun pickerSuccessCarriesSelectedUri() {
        assertEquals(
            PlaylistCoverPickerResult.Selected("content://picker/cover"),
            playlistCoverPickerResult("content://picker/cover"),
        )
    }

    @Test fun pickerCancellationDoesNotSelectOrPersistAnything() {
        assertEquals(PlaylistCoverPickerResult.Cancelled, playlistCoverPickerResult<String>(null))
    }
}
