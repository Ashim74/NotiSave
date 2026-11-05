package com.droidnova.notificationhistory.service

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReminderWindowTest {

    private val day = LocalDate.of(2026, 11, 5)
    private fun at(hour: Int, minute: Int) = day.atTime(hour, minute)

    @Test
    fun remindsCloseToTheChosenTime() {
        val eight = LocalTime.of(20, 0)
        assertTrue(DailyReminder.isNearReminderTime(at(20, 0), eight))
        assertTrue(DailyReminder.isNearReminderTime(at(19, 30), eight))
        assertTrue(DailyReminder.isNearReminderTime(at(22, 30), eight))
    }

    @Test
    fun skipsTooEarlyOrHoursLate() {
        val eight = LocalTime.of(20, 0)
        assertFalse(DailyReminder.isNearReminderTime(at(19, 0), eight))
        assertFalse(DailyReminder.isNearReminderTime(at(23, 0), eight))
    }

    @Test
    fun aLateNightTimeNeverSpillsIntoTheNextMorning() {
        val lateNight = LocalTime.of(23, 0)
        assertTrue(DailyReminder.isNearReminderTime(at(23, 45), lateNight))
        assertFalse(DailyReminder.isNearReminderTime(day.plusDays(1).atTime(0, 30), lateNight))
    }

    @Test
    fun morningTimesWorkToo() {
        val nine = LocalTime.of(9, 0)
        assertTrue(DailyReminder.isNearReminderTime(at(9, 10), nine))
        assertFalse(DailyReminder.isNearReminderTime(at(20, 0), nine))
    }
}
