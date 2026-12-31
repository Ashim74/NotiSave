package com.droidnova.notificationhistory.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SenderLabelTest {

    @Test
    fun aGroupTitleGivesTheSender() {
        assertEquals("Alice", senderLabel("Family: Alice", "Family"))
        assertEquals("Alice", senderLabel("Family (3 messages): Alice", "family"))
        assertEquals("Alice", senderLabel("Alice", "Family"))
    }

    @Test
    fun theChatNameAloneIsNotRepeated() {
        assertNull(senderLabel("Rahul", "Rahul"))
        assertNull(senderLabel("Rahul (2 messages)", "Rahul"))
        assertNull(senderLabel("PDF Test: Asha", "PDF Test: Asha"))
        assertNull(senderLabel("", "Rahul"))
    }
}
