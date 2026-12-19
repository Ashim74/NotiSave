package com.droidnova.notificationhistory.core.update

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val asked = 1_000_000_000_000L

    private fun after(days: Long) = UpdatePolicy.shouldAsk(asked, asked + TimeUnit.DAYS.toMillis(days))

    @Test
    fun asksTheFirstTime() = assertTrue(UpdatePolicy.shouldAsk(0L, asked))

    @Test
    fun staysQuietForThreeDaysAfterLater() {
        assertFalse(after(0))
        assertFalse(after(2))
        assertTrue(after(3))
    }

    @Test
    fun aClockSetBackDoesNotSilenceIt() = assertTrue(UpdatePolicy.shouldAsk(asked, asked - 1))
}
