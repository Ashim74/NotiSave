package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.utils.MAX_MESSAGE_LENGTH
import com.droidnova.notificationhistory.utils.MAX_TITLE_LENGTH
import com.droidnova.notificationhistory.utils.limitedTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongTextTest {

    private val huge = "word ".repeat(100_000)

    @Test
    fun `a huge title is cut wherever it comes from`() {
        listOf(
            chooseMeaningfulTitle(huge, null, null, null),
            chooseMeaningfulTitle(null, huge, null, null),
            chooseMeaningfulTitle(null, "Mail", "Mail $huge", null),
            chooseMeaningfulTitle(null, null, null, huge)
        ).forEach { assertEquals(MAX_TITLE_LENGTH, it.length) }
    }

    @Test
    fun `a huge message is cut, a normal one is untouched`() {
        assertTrue(combineMeaningfulText(listOf(listOf(huge)), "t").length <= MAX_MESSAGE_LENGTH)
        val many = (1..200).map { "$it " + "x".repeat(500) }
        assertTrue(combineMeaningfulText(listOf(many), "t").length <= MAX_MESSAGE_LENGTH)
        val mail = "line of a long mail ".repeat(200).trim()
        assertEquals(mail, combineMeaningfulText(listOf(listOf(mail)), "t"))
    }

    @Test(timeout = 5_000)
    fun `thousands of short lines do not hold up the listener`() {
        combineMeaningfulText(listOf(listOf((1..50_000).joinToString("\n") { "l$it" })), "t")
    }

    @Test
    fun `a huge chat name makes a short key and name`() {
        val identity = resolveConversationIdentity(
            ConversationSignals(packageName = "chat.app", conversationTitle = huge, isMessagingStyle = true)
        )!!
        assertTrue(identity.key.length < MAX_TITLE_LENGTH + 20)
        assertTrue(identity.displayName.length <= MAX_TITLE_LENGTH)
    }

    @Test
    fun `an emoji is never cut in half`() {
        (3..12).forEach { max ->
            val cut = "😀".repeat(20).limitedTo(max)
            assertTrue(cut.length <= max)
            assertFalse(cut.dropLast(1).last().isHighSurrogate())
        }
        assertEquals("abc", "abc".limitedTo(3))
    }
}
