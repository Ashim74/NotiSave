package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.service.SoloCancels.Companion.REASON_APP_CANCEL
import com.droidnova.notificationhistory.service.SoloCancels.Companion.REASON_GROUP_SUMMARY_CANCELED
import com.droidnova.notificationhistory.service.SoloCancels.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Timings are the ones measured on a Vivo (Android 16) with WhatsApp, 2026-11-27. */
class SoloCancelsTest {

    private val pkg = "com.whatsapp"
    private val key = "0|com.whatsapp|1|tag"
    private val message = ExtractedMessage(sender = "Mantsha", text = "Del5", timestamp = 1_000L)
    private val reasonSwipe = 2

    @Test
    fun `summary first then chat taken with it is a deletion`() {
        val cancels = SoloCancels()
        assertNull(cancels.onSummaryRemoved(pkg, at = 10_000, reason = REASON_APP_CANCEL))
        assertEquals(Verdict.Deleted, cancels.onThreadRemoved(pkg, key, message, at = 10_013, reason = REASON_GROUP_SUMMARY_CANCELED))
    }

    @Test
    fun `summary first then chat cancelled on its own right after is a deletion`() {
        val cancels = SoloCancels()
        cancels.onSummaryRemoved(pkg, at = 10_000, reason = REASON_APP_CANCEL)
        assertEquals(Verdict.Deleted, cancels.onThreadRemoved(pkg, key, message, at = 10_008, reason = REASON_APP_CANCEL))
    }

    @Test
    fun `chat read then summary a few hundred milliseconds later is not a deletion`() {
        listOf(50L, 85L, 163L, 256L, 416L).forEach { gap ->
            val cancels = SoloCancels()
            assertEquals(Verdict.Wait, cancels.onThreadRemoved(pkg, key, message, at = 10_000, reason = REASON_APP_CANCEL))
            assertEquals(Verdict.NotDeleted, cancels.onSummaryRemoved(pkg, at = 10_000 + gap, reason = REASON_APP_CANCEL)?.verdict)
        }
    }

    @Test
    fun `summary swiped by the user is never a deletion`() {
        val cancels = SoloCancels()
        cancels.onSummaryRemoved(pkg, at = 10_000, reason = reasonSwipe)
        assertEquals(Verdict.NotDeleted, cancels.onThreadRemoved(pkg, key, message, at = 10_003, reason = REASON_GROUP_SUMMARY_CANCELED))
    }

    @Test
    fun `chat removed by the user is never a deletion`() {
        val cancels = SoloCancels()
        assertEquals(Verdict.NotDeleted, cancels.onThreadRemoved(pkg, key, message, at = 10_000, reason = reasonSwipe))
    }

    @Test
    fun `an old summary removal does not decide a later chat`() {
        val cancels = SoloCancels()
        cancels.onSummaryRemoved(pkg, at = 10_000, reason = REASON_APP_CANCEL)
        assertEquals(Verdict.Wait, cancels.onThreadRemoved(pkg, key, message, at = 30_000, reason = REASON_APP_CANCEL))
    }

    @Test
    fun `summary that stays leaves the message to a guess once`() {
        val cancels = SoloCancels()
        assertEquals(Verdict.Wait, cancels.onThreadRemoved(pkg, key, message, at = 10_000, reason = REASON_APP_CANCEL))
        assertEquals(message, cancels.expire(pkg, message))
        assertNull(cancels.expire(pkg, message))
        // Already decided: a late summary has nothing to decide.
        assertNull(cancels.onSummaryRemoved(pkg, at = 20_000, reason = REASON_APP_CANCEL))
    }

    @Test
    fun `a decided message is not guessed again`() {
        val cancels = SoloCancels()
        cancels.onThreadRemoved(pkg, key, message, at = 10_000, reason = REASON_APP_CANCEL)
        cancels.onSummaryRemoved(pkg, at = 10_300, reason = REASON_APP_CANCEL)
        assertNull(cancels.expire(pkg, message))
    }

    @Test
    fun `marked as read, with the summary right behind the chat, is not a deletion`() {
        val cancels = SoloCancels()
        cancels.onThreadRemoved(pkg, key, message, at = 10_000, reason = REASON_APP_CANCEL)
        val decided = cancels.onSummaryRemoved(pkg, at = 10_022, reason = REASON_APP_CANCEL)
        assertEquals(Verdict.NotDeleted, decided?.verdict)
    }

    @Test
    fun `summary first is a deletion`() {
        val cancels = SoloCancels()
        cancels.onSummaryRemoved(pkg, at = 10_000, reason = REASON_APP_CANCEL)
        assertEquals(Verdict.Deleted, cancels.onThreadRemoved(pkg, key, message, at = 10_007, reason = REASON_GROUP_SUMMARY_CANCELED))
    }

    @Test
    fun `summary saying deleted for the chat decides it in either order`() {
        val before = SoloCancels()
        assertNull(before.onSummarySaysDeleted(pkg, "Mantsha", at = 10_000))
        assertEquals(Verdict.Deleted, before.onThreadRemoved(pkg, key, message, at = 10_007, reason = REASON_APP_CANCEL, title = "Mantsha"))

        val after = SoloCancels()
        after.onThreadRemoved(pkg, key, message, at = 10_000, reason = REASON_APP_CANCEL, title = "Mantsha")
        assertEquals(Verdict.Deleted, after.onSummarySaysDeleted(pkg, "Mantsha", at = 10_200)?.verdict)
    }

    @Test
    fun `summary saying deleted for another chat decides nothing`() {
        val cancels = SoloCancels()
        cancels.onSummarySaysDeleted(pkg, "Mami", at = 10_000)
        assertEquals(Verdict.Wait, cancels.onThreadRemoved(pkg, key, message, at = 10_007, reason = REASON_APP_CANCEL, title = "Mantsha"))
    }
}
