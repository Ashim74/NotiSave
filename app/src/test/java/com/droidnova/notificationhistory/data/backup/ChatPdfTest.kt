package com.droidnova.notificationhistory.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatPdfTest {

    private fun fit(from: Int, count: Int, room: Float) =
        ChatPdf.linesThatFit(from, count, room) { (it - from + 1) * 10 }

    @Test
    fun aLongMessageIsSplitWhereThePageEnds() {
        assertEquals(3, fit(from = 0, count = 10, room = 35f))
        assertEquals(6, fit(from = 3, count = 10, room = 30f))
        assertEquals(10, fit(from = 8, count = 10, room = 500f))
        assertEquals(4, fit(from = 4, count = 10, room = 9f))
    }

    @Test
    fun theFileNameKeepsTheChatNameWithoutForbiddenCharacters() {
        assertEquals("Rahul.pdf", ChatPdf.fileName("Rahul"))
        assertEquals("Work Team A.pdf", ChatPdf.fileName("Work/Team: \"A\""))
        assertEquals("माँ 🎉.pdf", ChatPdf.fileName("माँ 🎉"))
        assertEquals("chat.pdf", ChatPdf.fileName("???"))
    }
}
