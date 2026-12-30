package com.example.melody.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayNameValidatorTest {
    @Test
    fun trimsEdgeWhitespaceAndCountsUnicodeCodePoints() {
        assertNull(DisplayNameValidator.validate("\tZoë\n"))
        assertNull(DisplayNameValidator.validate("雪".repeat(50)))
        assertEquals(DisplayNameValidator.LENGTH_ERROR, DisplayNameValidator.validate("  A  "))
        assertEquals(DisplayNameValidator.LENGTH_ERROR, DisplayNameValidator.validate("雪".repeat(51)))
    }

    @Test
    fun acceptsUnicodeSpacesAndCommonPunctuation() {
        assertNull(DisplayNameValidator.validate("O'Brien, Jr. (Live)!"))
        assertNull(DisplayNameValidator.validate("Mélody 山田"))
    }

    @Test
    fun rejectsControlCharactersInsideName() {
        assertEquals(DisplayNameValidator.CONTROL_ERROR, DisplayNameValidator.validate("Me\tlody"))
        assertEquals(DisplayNameValidator.CONTROL_ERROR, DisplayNameValidator.validate("Me\nlody"))
        assertEquals(DisplayNameValidator.CONTROL_ERROR, DisplayNameValidator.validate("Me\u0001lody"))
    }
}
