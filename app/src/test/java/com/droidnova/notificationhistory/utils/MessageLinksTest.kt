package com.droidnova.notificationhistory.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLinksTest {
    private fun urls(text: String) = MessageLinks.find(text).map { it.url }

    @Test
    fun findsSharedLinks() {
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ?si=a_B-1"), urls("Dekho https://youtu.be/dQw4w9WgXcQ?si=a_B-1 mast hai"))
        assertEquals(
            listOf("https://www.instagram.com/reel/C1/?igsh=x==", "http://a.in"),
            urls("https://www.instagram.com/reel/C1/?igsh=x==\nhttp://a.in")
        )
        assertEquals(listOf("https://maps.app.goo.gl/x,y!z;1"), urls("https://maps.app.goo.gl/x,y!z;1"))
    }

    @Test
    fun opensWwwAndCapitalLetters() {
        assertEquals(listOf("https://www.youtube.com/watch?v=Ab"), urls("www.youtube.com/watch?v=Ab"))
        assertEquals(listOf("https://Example.com/Path"), urls("Https://Example.com/Path"))
    }

    @Test
    fun leavesTheSentenceOutOfTheLink() {
        val text = "(see https://a.com/b)."
        val link = MessageLinks.find(text).single()
        assertEquals("https://a.com/b", text.substring(link.start, link.end))
        assertEquals(listOf("https://en.wikipedia.org/wiki/A_(b)"), urls("https://en.wikipedia.org/wiki/A_(b)!"))
    }

    @Test
    fun ignoresPlainText() {
        assertTrue(urls("ok.done, 5:30 pe milte hain. https:// www. awww.nice").isEmpty())
    }

    @Test(timeout = 2_000)
    fun staysFastOnTheLongestMessage() {
        MessageLinks.find("https://" + "a.".repeat(10_000))
        MessageLinks.find("https://a" + ")".repeat(3_000))
    }
}
