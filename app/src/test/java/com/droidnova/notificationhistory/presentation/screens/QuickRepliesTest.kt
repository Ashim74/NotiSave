package com.droidnova.notificationhistory.presentation.screens

import com.droidnova.notificationhistory.presentation.screens.conversations.MAX_QUICK_REPLIES
import com.droidnova.notificationhistory.presentation.screens.conversations.MAX_QUICK_REPLY_LENGTH
import com.droidnova.notificationhistory.presentation.screens.conversations.addQuickReply
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickRepliesTest {

    @Test
    fun addsTrimmedOnOneLine() {
        assertEquals(listOf("OK", "On my way"), addQuickReply(listOf("OK"), "  On my\nway "))
    }

    @Test
    fun ignoresBlankDuplicateAndFull() {
        val full = List(MAX_QUICK_REPLIES) { "r$it" }
        assertEquals(listOf("OK"), addQuickReply(listOf("OK"), "  "))
        assertEquals(listOf("OK"), addQuickReply(listOf("OK"), " OK "))
        assertEquals(full, addQuickReply(full, "one more"))
    }

    @Test
    fun cutsLongText() {
        assertEquals(MAX_QUICK_REPLY_LENGTH, addQuickReply(emptyList(), "a".repeat(500)).single().length)
    }
}
