package com.droidnova.notificationhistory.service

import org.junit.Assert.assertEquals
import org.junit.Test

class VanishedMessagesTest {

    private fun msg(text: String, time: Long) = ExtractedMessage(sender = "Andrea", text = text, timestamp = time)

    private fun saved(id: Long, text: String, time: Long) =
        SavedThreadMessage(id = id, messageTime = time, contentFingerprint = msg(text, time).fingerprint())

    // Messages "1".."9" saved at times 100..900, ids 1..9.
    private val thread = (1..9).map { saved(it.toLong(), "$it", it * 100L) }

    @Test
    fun `messages removed from the middle of the thread are deleted`() {
        // The video: 2, 4, 6, 8 deleted for everyone, WhatsApp re-posts 1, 3, 5, 7, 9.
        val posted = listOf(1, 3, 5, 7, 9).map { msg("$it", it * 100L) }
        assertEquals(listOf(2L, 4L, 6L, 8L), findVanishedMessageIds(thread, posted))
    }

    @Test
    fun `the newest message removed is deleted`() {
        val posted = (1..8).map { msg("$it", it * 100L) }
        assertEquals(listOf(9L), findVanishedMessageIds(thread, posted))
    }

    @Test
    fun `older messages scrolled out of a full thread are not deleted`() {
        val posted = (4..9).map { msg("$it", it * 100L) } + msg("10", 1000L)
        assertEquals(emptyList<Long>(), findVanishedMessageIds(thread, posted))
    }

    @Test
    fun `an unchanged or edited thread deletes nothing`() {
        val same = (1..9).map { msg("$it", it * 100L) }
        assertEquals(emptyList<Long>(), findVanishedMessageIds(thread, same))
        val edited = same.map { if (it.timestamp == 500L) it.copy(text = "five, edited") else it }
        assertEquals(emptyList<Long>(), findVanishedMessageIds(thread, edited))
    }

    @Test
    fun `of two messages in the same second, the one no longer shown is deleted`() {
        val rows = listOf(saved(1, "a", 100), saved(2, "b", 100), saved(3, "c", 200))
        val posted = listOf(msg("b", 100), msg("c", 200))
        assertEquals(listOf(1L), findVanishedMessageIds(rows, posted))
    }

    @Test
    fun `the oldest message removed with nothing new is deleted`() {
        // Seen on a device: 1..5 shown, the sender deletes 1, WhatsApp re-posts 2..5.
        val rows = thread.take(5)
        val before = (1..5).map { msg("$it", it * 100L) }
        val after = (2..5).map { msg("$it", it * 100L) }
        assertEquals(listOf(1L), findVanishedMessageIds(rows, after, previouslyShown = before))
    }

    @Test
    fun `deletions one after another are each found`() {
        // Seen on a device: 1, 2, 3 shown; 2 deleted, then 1.
        val rows = thread.take(3)
        val first = listOf(1, 2, 3).map { msg("$it", it * 100L) }
        val second = listOf(1, 3).map { msg("$it", it * 100L) }
        val third = listOf(msg("3", 300L))
        assertEquals(listOf(2L), findVanishedMessageIds(rows, second, previouslyShown = first))
        assertEquals(listOf(1L), findVanishedMessageIds(rows, third, previouslyShown = second))
    }

    @Test
    fun `an old message pushed out by a new one is not deleted`() {
        val before = (1..5).map { msg("$it", it * 100L) }
        val after = (2..5).map { msg("$it", it * 100L) } + msg("6", 600L)
        val rows = thread.take(6)
        assertEquals(emptyList<Long>(), findVanishedMessageIds(rows, after, previouslyShown = before))
    }

    @Test
    fun `an edit with the previous thread known deletes nothing`() {
        val before = (1..5).map { msg("$it", it * 100L) }
        val after = before.map { if (it.timestamp == 100L) it.copy(text = "one, edited") else it }
        assertEquals(emptyList<Long>(), findVanishedMessageIds(thread.take(5), after, previouslyShown = before))
    }

    @Test
    fun `the last message left after a deletion and cancelled at once was deleted`() {
        // Seen on a device: Y1, Y2, Y3 shown; Y1 and Y3 deleted, Y2 left; cancelled 110 ms later.
        val survivors = LoneSurvivors(windowMs = 1_000)
        val all = listOf(msg("Y1", 100), msg("Y2", 200), msg("Y3", 300))
        val left = listOf(msg("Y2", 200))
        survivors.onPosted("chat", previous = all, posted = left, now = 5_000)
        assertEquals(msg("Y2", 200), survivors.take("chat", now = 5_110))
    }

    @Test
    fun `the last message left is kept when the thread stays shown`() {
        // Seen on a device: X1 and X2 deleted, X3 kept; the thread was cancelled 10 s later.
        val survivors = LoneSurvivors(windowMs = 1_000)
        val all = listOf(msg("X1", 100), msg("X2", 200), msg("X3", 300))
        survivors.onPosted("chat", previous = all, posted = listOf(msg("X3", 300)), now = 5_000)
        assertEquals(null, survivors.take("chat", now = 15_300))
    }

    @Test
    fun `a single new message is not a survivor`() {
        assertEquals(false, isLoneSurvivorOfDeletion(previous = null, posted = listOf(msg("1", 100))))
        // A new thread after the old one went: its message was never in the previous post.
        assertEquals(
            false,
            isLoneSurvivorOfDeletion(listOf(msg("1", 100), msg("2", 200)), listOf(msg("3", 300)))
        )
        // A later post of the same thread forgets the survivor.
        val survivors = LoneSurvivors(windowMs = 1_000)
        survivors.onPosted("chat", listOf(msg("1", 100), msg("2", 200)), listOf(msg("2", 200)), now = 0)
        survivors.onPosted("chat", listOf(msg("2", 200)), listOf(msg("2", 200), msg("3", 300)), now = 50)
        assertEquals(null, survivors.take("chat", now = 100))
    }

    @Test
    fun `a lone message cancelled soon after it arrived counts as deleted`() {
        // Seen on a device: "Yeah" alone, deleted for everyone, cancelled 2.6 s later.
        val solo = SoloMessages(windowMs = 60_000)
        solo.onPosted("chat", listOf(msg("Yeah", 100)), now = 10_000)
        assertEquals(SoloMessages.Solo(msg("Yeah", 100), 10_000), solo.take("chat", now = 12_600))
        // Taken once: a second removal of the same key decides nothing.
        assertEquals(null, solo.take("chat", now = 12_700))
    }

    @Test
    fun `a lone message cancelled after the window is not deleted`() {
        val solo = SoloMessages(windowMs = 60_000)
        solo.onPosted("chat", listOf(msg("Hi", 100)), now = 0)
        assertEquals(null, solo.take("chat", now = 60_001))
    }

    @Test
    fun `the window counts from the first arrival of the message`() {
        val solo = SoloMessages(windowMs = 60_000)
        solo.onPosted("chat", listOf(msg("Hi", 100)), now = 0)
        solo.onPosted("chat", listOf(msg("Hi", 100)), now = 50_000) // same message re-posted
        assertEquals(null, solo.take("chat", now = 70_000))
    }

    @Test
    fun `a thread with several messages or no times is not a lone message`() {
        val solo = SoloMessages(windowMs = 60_000)
        solo.onPosted("chat", listOf(msg("Hi", 100)), now = 0)
        solo.onPosted("chat", listOf(msg("Hi", 100), msg("There", 200)), now = 1_000)
        assertEquals(null, solo.take("chat", now = 2_000))
        solo.onPosted("other", listOf(msg("Hi", 0)), now = 0)
        assertEquals(null, solo.take("other", now = 1_000))
    }

    @Test
    fun `a thread without message times decides nothing`() {
        val posted = listOf(msg("1", 0L), msg("3", 300L))
        assertEquals(emptyList<Long>(), findVanishedMessageIds(thread, posted))
    }

    @Test
    fun `a message gone the moment it arrived was not deleted`() {
        // Chat open as it arrives: WhatsApp cancelled it 16 ms later (Vivo, 2026-12-08).
        assertEquals(true, SoloMessages.tooSoonToBeDeleted(arrivedAt = 1_000, now = 1_016))
        assertEquals(true, SoloMessages.tooSoonToBeDeleted(arrivedAt = 1_000, now = 2_499))
        // A sender takes seconds to delete for everyone.
        assertEquals(false, SoloMessages.tooSoonToBeDeleted(arrivedAt = 1_000, now = 4_000))
    }

    @Test
    fun `a message whose own time moved is not deleted`() {
        // Telegram: "T8" saved from its push, shown a second earlier once "T9" arrives.
        val rows = listOf(saved(1, "T8", 880_000))
        val before = listOf(msg("T8", 880_000))
        val after = listOf(msg("T8", 879_000), msg("T9", 885_000))
        assertEquals(emptyList<Long>(), findVanishedMessageIds(rows, after, previouslyShown = before))
    }

    @Test
    fun `the same text sent much later does not hide a deletion`() {
        val rows = listOf(saved(1, "a", 100_000), saved(2, "ok", 200_000))
        val after = listOf(msg("a", 100_000), msg("ok", 900_000))
        assertEquals(listOf(2L), findVanishedMessageIds(rows, after))
    }
}
