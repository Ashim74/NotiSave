package com.droidnova.notificationhistory.presentation.screens

import com.droidnova.notificationhistory.presentation.screens.conversations.escapeLike
import org.junit.Assert.assertEquals
import org.junit.Test

class EscapeLikeTest {

    @Test
    fun likesOwnSignsBecomePlainCharacters() {
        assertEquals("kal milte", escapeLike("kal milte"))
        assertEquals("50\\%", escapeLike("50%"))
        assertEquals("a\\_b\\\\c", escapeLike("a_b\\c"))
    }
}
