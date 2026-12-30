package com.droidnova.notificationhistory.service

import android.content.Context
import java.time.LocalDateTime
import java.time.LocalTime

/** The next moment it is [minuteOfDay]: later today, else tomorrow. */
internal fun nextAt(minuteOfDay: Int, now: LocalDateTime): LocalDateTime {
    val today = now.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
    return if (today.isAfter(now)) today else today.plusDays(1)
}

/** The time the user last picked by hand when scheduling a message, offered first the next time. */
internal object LastPickedTime {

    private const val PREFS_NAME = "schedule_times"
    private const val KEY_MINUTE = "last_minute"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, time: LocalDateTime) =
        prefs(context).edit().putInt(KEY_MINUTE, time.hour * 60 + time.minute).apply()

    fun next(context: Context, now: LocalDateTime): LocalDateTime? =
        prefs(context).getInt(KEY_MINUTE, -1).takeIf { it >= 0 }?.let { nextAt(it, now) }
}
