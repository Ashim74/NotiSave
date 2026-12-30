package com.droidnova.notificationhistory.service

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class LastPickedTimeTest {

    @Test
    fun itIsTodayWhileStillAheadElseTomorrow() {
        val now = LocalDateTime.of(2026, 12, 31, 21, 30)
        assertEquals(LocalDateTime.of(2026, 12, 31, 21, 31), nextAt(21 * 60 + 31, now))
        assertEquals(LocalDateTime.of(2027, 1, 1, 21, 30), nextAt(21 * 60 + 30, now))
        assertEquals(LocalDateTime.of(2027, 1, 1, 8, 0), nextAt(8 * 60, now))
    }
}
