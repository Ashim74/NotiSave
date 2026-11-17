package com.droidnova.notificationhistory.data.model

import java.time.LocalDate
import java.time.ZoneId

enum class HistoryDateFilter {
    AllTime,
    Today,
    Yesterday,
    Last7Days,
    Last30Days,
    Custom
}

/**
 * A window of the day on the phone's clock, applied on every day the date filter allows
 * (Premium). [startMinute] is inclusive and [endMinute] exclusive, both minutes after midnight
 * (0..1439). An end before the start wraps past midnight: 22:00–02:00 is a night window.
 */
data class TimeOfDayRange(val startMinute: Int, val endMinute: Int) {
    init {
        require(startMinute in 0 until MINUTES_PER_DAY) { "startMinute out of range: $startMinute" }
        require(endMinute in 0 until MINUTES_PER_DAY) { "endMinute out of range: $endMinute" }
        require(startMinute != endMinute) { "An empty time window matches nothing" }
    }

    /**
     * Whether [minuteOfDay] falls in the window. Measured as minutes since the start, wrapping
     * at midnight, so one rule covers both plain and overnight windows; the DAO's SQL uses this
     * exact formula.
     */
    operator fun contains(minuteOfDay: Int): Boolean =
        (minuteOfDay - startMinute + MINUTES_PER_DAY) % MINUTES_PER_DAY <
            (endMinute - startMinute + MINUTES_PER_DAY) % MINUTES_PER_DAY

    companion object {
        const val MINUTES_PER_DAY = 24 * 60

        /** What the DAO takes for "no time filter". */
        const val NONE = -1
    }
}

data class HistoryFilterState(
    val searchQuery: String = "",
    val packageName: String? = null,
    val dateFilter: HistoryDateFilter = HistoryDateFilter.AllTime,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    /** Premium time-of-day window; null shows every time of day. */
    val timeOfDay: TimeOfDayRange? = null,
    /** The "Archived" chip: show archived messages instead of the normal list. Not a filter. */
    val showArchived: Boolean = false
) {
    val hasActiveFilters: Boolean
        get() = packageName != null || dateFilter != HistoryDateFilter.AllTime || timeOfDay != null
}

data class HistoryDateBounds(
    val startInclusive: Long,
    val endExclusive: Long
)

fun HistoryFilterState.toDateBounds(
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault()
): HistoryDateBounds {
    val (startDate, endDateExclusive) = when (dateFilter) {
        HistoryDateFilter.AllTime -> return HistoryDateBounds(Long.MIN_VALUE, Long.MAX_VALUE)
        HistoryDateFilter.Today -> today to today.plusDays(1)
        HistoryDateFilter.Yesterday -> today.minusDays(1) to today
        HistoryDateFilter.Last7Days -> today.minusDays(6) to today.plusDays(1)
        HistoryDateFilter.Last30Days -> today.minusDays(29) to today.plusDays(1)
        HistoryDateFilter.Custom -> {
            val start = requireNotNull(customStartDate) { "Custom start date is required" }
            val end = requireNotNull(customEndDate) { "Custom end date is required" }
            require(!start.isAfter(end)) { "Start date must not be after end date" }
            start to end.plusDays(1)
        }
    }

    return HistoryDateBounds(
        startInclusive = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli(),
        endExclusive = endDateExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
    )
}
