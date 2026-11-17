package com.droidnova.notificationhistory.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeOfDayRangeTest {

    private fun at(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun plainWindowIncludesStartAndExcludesEnd() {
        val afternoon = TimeOfDayRange(at(14), at(16))
        assertTrue(at(14) in afternoon)
        assertTrue(at(15, 59) in afternoon)
        assertFalse(at(16) in afternoon)
        assertFalse(at(13, 59) in afternoon)
        assertFalse(at(23, 30) in afternoon)
    }

    @Test
    fun overnightWindowWrapsPastMidnight() {
        val night = TimeOfDayRange(at(22), at(2))
        assertTrue(at(22) in night)
        assertTrue(at(23, 59) in night)
        assertTrue(0 in night)
        assertTrue(at(1, 59) in night)
        assertFalse(at(2) in night)
        assertFalse(at(12) in night)
        assertFalse(at(21, 59) in night)
    }

    @Test
    fun windowEndingAtMidnightKeepsTheLastMinute() {
        val evening = TimeOfDayRange(at(18), 0)
        assertTrue(at(23, 59) in evening)
        assertFalse(0 in evening)
        assertFalse(at(17, 59) in evening)
    }

    @Test
    fun emptyOrOutOfRangeWindowsAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { TimeOfDayRange(at(9), at(9)) }
        assertThrows(IllegalArgumentException::class.java) { TimeOfDayRange(-1, at(9)) }
        assertThrows(IllegalArgumentException::class.java) { TimeOfDayRange(at(9), 24 * 60) }
    }

    @Test
    fun timeWindowCountsAsAnActiveFilter() {
        assertFalse(HistoryFilterState().hasActiveFilters)
        assertTrue(HistoryFilterState(timeOfDay = TimeOfDayRange(at(9), at(10))).hasActiveFilters)
    }
}
