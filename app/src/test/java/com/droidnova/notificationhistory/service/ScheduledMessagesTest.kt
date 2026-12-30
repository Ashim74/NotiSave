package com.droidnova.notificationhistory.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledMessagesTest {

    private val at = 1_000_000_000L
    private val minute = 60_000L

    @Test
    fun waitsUntilItIsDue() {
        assertEquals(DueAction.WAIT, dueAction(at, at - 10 * minute))
    }

    @Test
    fun sendsOnTimeOrALittleLate() {
        assertEquals(DueAction.SEND, dueAction(at, at - minute / 2))
        assertEquals(DueAction.SEND, dueAction(at, at))
        assertEquals(DueAction.SEND, dueAction(at, at + 20 * minute))
    }

    @Test
    fun asksWhenThePhoneWasOffAtThatTime() {
        assertEquals(DueAction.ASK, dueAction(at, at + 5 * 60 * minute))
    }
}
