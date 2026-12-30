package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyTest {
    private val now = 10_000_000_000L
    private val on = AutoReplySettings(enabled = true, chosen = mapOf("chat" to "Rahul"))

    private fun answers(
        settings: AutoReplySettings = on,
        packageName: String = "com.whatsapp",
        isGroup: Boolean = false,
        messageAt: Long = now,
        lastOwnMessageAt: Long? = null,
        lastAutoReplyAt: Long? = null
    ) = AutoReply.shouldAnswer(settings, packageName, "chat", isGroup, messageAt, lastOwnMessageAt, lastAutoReplyAt, now)

    @Test
    fun answersNewOneToOneWhatsAppMessages() {
        assertTrue(answers())
        assertTrue(answers(packageName = "com.whatsapp.w4b"))
    }

    @Test
    fun staysSilentWhenOffInGroupsAndForOtherApps() {
        assertFalse(answers(settings = AutoReplySettings()))
        assertFalse(answers(isGroup = true))
        assertFalse(answers(packageName = "org.telegram.messenger"))
    }

    @Test
    fun onlyChosenChatsAreAnswered() {
        assertTrue(answers())
        assertFalse(answers(settings = on.copy(chosen = emptyMap())))
        assertFalse(answers(settings = on.copy(chosen = mapOf("other" to "Ali"))))
    }

    @Test
    fun freePlanAnswersOnePersonAndKeepsTheChosenHours() {
        val two = on.copy(chosen = mapOf("chat" to "Rahul", "zoe" to "Zoe"), answerWhen = AutoReplyWhen.SET_TIME)
        assertTrue(two.forPlan(premium = true) == two)
        val free = two.forPlan(premium = false)
        assertTrue(free.allows("chat"))
        assertFalse(free.allows("zoe"))
        assertTrue(free.answerWhen == AutoReplyWhen.SET_TIME)
    }

    @Test
    fun samePersonIsAnsweredAgainOnlyAfterTheChosenTime() {
        val hour = 3_600_000L
        assertFalse(answers(lastAutoReplyAt = now - hour + 1))
        assertTrue(answers(lastAutoReplyAt = now - hour))

        val daily = on.copy(repeat = AutoReplyRepeat.AFTER_DAY)
        assertTrue(answers(settings = daily))
        assertFalse(answers(settings = daily, lastAutoReplyAt = now - 24 * hour + 1))
        assertTrue(answers(settings = daily, lastAutoReplyAt = now - 24 * hour))
    }

    @Test
    fun neverAgainStartsOverWhenAutoReplyIsTurnedOnAgain() {
        val once = on.copy(repeat = AutoReplyRepeat.NEVER, onSince = 1_000)
        assertTrue(answers(settings = once))
        assertFalse(answers(settings = once, lastAutoReplyAt = 1_000))
        assertTrue(answers(settings = once.copy(onSince = 2_000), lastAutoReplyAt = 1_000))
    }

    @Test
    fun answersAlwaysOnlyWhileLockedOrOnlyInTheSetHours() {
        val noon = 12 * 60
        assertTrue(on.isActive(noon, phoneLocked = false))

        val locked = on.copy(answerWhen = AutoReplyWhen.PHONE_LOCKED)
        assertTrue(locked.isActive(noon, phoneLocked = true))
        assertFalse(locked.isActive(noon, phoneLocked = false))

        val night = on.copy(answerWhen = AutoReplyWhen.SET_TIME)
        assertFalse(night.isActive(22 * 60 - 1, phoneLocked = true))
        assertTrue(night.isActive(22 * 60, phoneLocked = false))
        assertTrue(night.isActive(0, phoneLocked = false))
        assertFalse(night.isActive(7 * 60, phoneLocked = false))
        assertTrue(night.copy(hours = TimeOfDayRange(9 * 60, 17 * 60)).isActive(noon, phoneLocked = false))
    }

    @Test
    fun oldMessagesAreNotAnswered() {
        assertTrue(answers(messageAt = now - AutoReply.MAX_MESSAGE_AGE_MS))
        assertFalse(answers(messageAt = now - AutoReply.MAX_MESSAGE_AGE_MS - 1))
    }

    @Test
    fun chatTheUserJustWroteInIsLeftAlone() {
        assertFalse(answers(lastOwnMessageAt = now - 1_000))
        assertTrue(answers(lastOwnMessageAt = now - AutoReply.COOLDOWN_MS))
    }

    @Test
    fun gateLetsOneReplyPerChatThroughUntilTheCooldownEnds() {
        val gate = AutoReplyGate(cooldownMs = 100)
        assertTrue(gate.tryTake("a", now))
        assertFalse(gate.tryTake("a", now + 99))
        assertTrue(gate.tryTake("b", now + 99))
        assertTrue(gate.tryTake("a", now + 100))
    }

    @Test
    fun releasedChatCanBeAnsweredAgain() {
        val gate = AutoReplyGate(cooldownMs = 100)
        assertTrue(gate.tryTake("a", now))
        gate.release("a")
        assertTrue(gate.tryTake("a", now + 1))
    }
}
