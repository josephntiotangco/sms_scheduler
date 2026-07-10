package com.example.scheduledmessage.system

import com.example.scheduledmessage.data.ScheduleType
import java.util.Calendar

object ScheduleCalculator {
    const val MONDAY = 1 shl 0
    const val TUESDAY = 1 shl 1
    const val WEDNESDAY = 1 shl 2
    const val THURSDAY = 1 shl 3
    const val FRIDAY = 1 shl 4
    const val SATURDAY = 1 shl 5
    const val SUNDAY = 1 shl 6

    val weekdays: List<Pair<String, Int>> = listOf(
        "Mon" to MONDAY,
        "Tue" to TUESDAY,
        "Wed" to WEDNESDAY,
        "Thu" to THURSDAY,
        "Fri" to FRIDAY,
        "Sat" to SATURDAY,
        "Sun" to SUNDAY
    )

    fun minutesFromHourMinute(hour: Int, minute: Int): Int {
        return (hour.coerceIn(0, 23) * 60) + minute.coerceIn(0, 59)
    }

    fun nextRunAt(
        scheduleType: ScheduleType,
        onceAt: Long,
        timeOfDayMinutes: Int,
        daysOfWeekMask: Int,
        afterMillis: Long = System.currentTimeMillis()
    ): Long {
        return when (scheduleType) {
            ScheduleType.Once -> onceAt
            ScheduleType.Daily -> nextDailyRun(timeOfDayMinutes, afterMillis)
            ScheduleType.WeeklyDays -> nextWeeklyRun(timeOfDayMinutes, daysOfWeekMask, afterMillis)
        }
    }

    fun nextAfterCompleted(
        scheduleType: ScheduleType,
        timeOfDayMinutes: Int,
        daysOfWeekMask: Int,
        completedAt: Long = System.currentTimeMillis()
    ): Long? {
        return when (scheduleType) {
            ScheduleType.Once -> null
            ScheduleType.Daily -> nextDailyRun(timeOfDayMinutes, completedAt + 60_000)
            ScheduleType.WeeklyDays -> nextWeeklyRun(timeOfDayMinutes, daysOfWeekMask, completedAt + 60_000)
        }
    }

    fun dayMaskLabel(mask: Int): String {
        if (mask == 0) return "No days selected"
        return weekdays.filter { (_, bit) -> mask and bit != 0 }.joinToString(", ") { it.first }
    }

    private fun nextDailyRun(timeOfDayMinutes: Int, afterMillis: Long): Long {
        val candidate = calendarAtTime(afterMillis, timeOfDayMinutes)
        if (candidate.timeInMillis <= afterMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return candidate.timeInMillis
    }

    private fun nextWeeklyRun(timeOfDayMinutes: Int, daysOfWeekMask: Int, afterMillis: Long): Long {
        require(daysOfWeekMask != 0) { "Select at least one day." }

        repeat(8) { offset ->
            val candidate = calendarAtTime(afterMillis, timeOfDayMinutes).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val bit = bitForCalendarDay(candidate.get(Calendar.DAY_OF_WEEK))
            if (daysOfWeekMask and bit != 0 && candidate.timeInMillis > afterMillis) {
                return candidate.timeInMillis
            }
        }

        return calendarAtTime(afterMillis, timeOfDayMinutes).apply {
            add(Calendar.DAY_OF_YEAR, 7)
        }.timeInMillis
    }

    private fun calendarAtTime(anchorMillis: Long, timeOfDayMinutes: Int): Calendar {
        val hour = timeOfDayMinutes / 60
        val minute = timeOfDayMinutes % 60
        return Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun bitForCalendarDay(dayOfWeek: Int): Int {
        return when (dayOfWeek) {
            Calendar.MONDAY -> MONDAY
            Calendar.TUESDAY -> TUESDAY
            Calendar.WEDNESDAY -> WEDNESDAY
            Calendar.THURSDAY -> THURSDAY
            Calendar.FRIDAY -> FRIDAY
            Calendar.SATURDAY -> SATURDAY
            else -> SUNDAY
        }
    }
}
