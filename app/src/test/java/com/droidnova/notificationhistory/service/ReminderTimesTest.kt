package com.droidnova.notificationhistory.service

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTimesTest {

    @Test
    fun `afternoon offers the same evening and the next morning`() {
        val times = reminderTimes(LocalDateTime.of(2026, 12, 31, 15, 30))
        assertEquals(LocalDateTime.of(2026, 12, 31, 16, 30), times.inAnHour)
        assertEquals(LocalDateTime.of(2026, 12, 31, 19, 0), times.evening)
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), times.tomorrow)
    }

    @Test
    fun `evening is not offered once it is near or past`() {
        assertNull(reminderTimes(LocalDateTime.of(2026, 12, 19, 18, 0)).evening)
        assertNull(reminderTimes(LocalDateTime.of(2026, 12, 19, 21, 0)).evening)
    }
}
