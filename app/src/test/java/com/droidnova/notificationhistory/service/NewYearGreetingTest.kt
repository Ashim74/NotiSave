package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.service.NewYearGreeting.Due
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class NewYearGreetingTest {
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(year, month, day, hour, minute)

    @Test
    fun `waits for the morning of the first`() {
        assertEquals(at(2027, 1, 1, 8), NewYearGreeting.nextRun(at(2026, 12, 29, 17), 0))
        assertEquals(at(2027, 1, 1, 8), NewYearGreeting.nextRun(at(2027, 1, 1, 0, 5), 0))
    }

    @Test
    fun `an update during the day still wishes, but once`() {
        assertEquals(at(2027, 1, 1, 13, 10), NewYearGreeting.nextRun(at(2027, 1, 1, 13), 0))
        assertEquals(at(2028, 1, 1, 8), NewYearGreeting.nextRun(at(2027, 1, 1, 13), 2027))
        assertEquals(at(2028, 1, 1, 8), NewYearGreeting.nextRun(at(2027, 1, 1, 22), 0))
        assertEquals(at(2028, 1, 1, 8), NewYearGreeting.nextRun(at(2027, 1, 2, 9), 0))
    }

    @Test
    fun `shows only in the daytime of the first`() {
        assertEquals(Due.Early, NewYearGreeting.due(at(2026, 12, 31, 23)))
        assertEquals(Due.Early, NewYearGreeting.due(at(2027, 1, 1, 7, 29)))
        assertEquals(Due.Now, NewYearGreeting.due(at(2027, 1, 1, 7, 30)))
        assertEquals(Due.Now, NewYearGreeting.due(at(2027, 1, 1, 21, 59)))
        assertEquals(Due.Over, NewYearGreeting.due(at(2027, 1, 1, 22)))
        assertEquals(Due.Over, NewYearGreeting.due(at(2027, 1, 2, 9)))
    }
}
