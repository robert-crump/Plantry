package com.example.plantry.ui.recipe

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeThumbnailTest {

    @Test
    fun initial_isTheFirstLetterUpperCased() {
        assertEquals("L", initial("linsen-Dal"))
    }

    @Test
    fun initial_skipsQuotesAndPunctuation() {
        assertEquals("O", initial("„Omas Gulasch“"))
    }

    @Test
    fun initial_takesADigit() {
        assertEquals("3", initial("3-Bohnen-Chili"))
    }

    @Test
    fun initial_keepsUmlauts() {
        assertEquals("Ä", initial("äpfel im Schlafrock"))
    }

    @Test
    fun initial_isBlankWithoutLetters() {
        assertEquals("", initial("!?"))
    }
}
