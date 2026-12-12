package com.dayline.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit


data class Schedule(
    val id: Long = 0L,
    val title: String,
    val description: String,
    val startDate: LocalDate,
    val startMinute: Int,
    val endMinute: Int,
    val recurrence: Recurrence = Recurrence.NONE,
    val weekdayMask: Int = 0,
    val repeatUntil: LocalDate? = null,
    val category: String = ScheduleCategories.PERSONAL,
    val isAllDay: Boolean = false,
    val reminderMinutesBefore: Int = 0
)

data class ScheduleException(
    val scheduleId: Long,
    val occurrenceDate: LocalDate,
    val isCancelled: Boolean = false,
    val title: String? = null,
    val description: String? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val isAllDay: Boolean? = null,
    val category: String? = null,
    val reminderMinutesBefore: Int? = null
)

data class ScheduleOccurrence(
    val scheduleId: Long,
    val occurrenceDate: LocalDate,
    val title: String,
    val description: String,
    val startMinute: Int,
    val endMinute: Int,
    val recurrence: Recurrence,
    val category: String,
    val isAllDay: Boolean,
    val reminderMinutesBefore: Int,
    val isException: Boolean
) {
    fun reminderAtMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long? {
        if (reminderMinutesBefore <= 0) return null
        val eventTime = if (isAllDay) LocalTime.of(9, 0) else LocalTime.of(startMinute / 60, startMinute % 60)
        return occurrenceDate.atTime(eventTime)
            .minusMinutes(reminderMinutesBefore.toLong())
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }
}

enum class Recurrence(val label: String, val wireValue: String) {
    NONE("Does not repeat", "none"),
    DAILY("Every day", "daily"),
    WEEKDAYS("Every weekday", "weekdays"),
    WEEKLY("Weekly", "weekly"),
    MONTHLY("Monthly", "monthly"),
    YEARLY("Yearly", "yearly");

    companion object {
        fun fromWire(value: String): Recurrence =
            entries.firstOrNull { it.wireValue == value } ?: NONE
    }
}

object ScheduleCategories {
    const val PERSONAL = "Personal"
    const val WORK = "Work"
    const val HEALTH = "Health"
    const val EXERCISE = "Exercise"
    const val STUDY = "Study"
    const val SOCIAL = "Social"
    const val OTHER = "Other"

    val all = listOf(PERSONAL, WORK, HEALTH, EXERCISE, STUDY, SOCIAL, OTHER)
}

object ReminderOptions {
    const val NONE = 0
    val minutes = listOf(0, 5, 10, 15, 30, 60, 1440)
    fun label(value: Int): String = when (value) {
        0 -> "No reminder"
        5 -> "5 minutes before"
        10 -> "10 minutes before"
        15 -> "15 minutes before"
        30 -> "30 minutes before"
        60 -> "1 hour before"
        1440 -> "1 day before"
        else -> "$value minutes before"
    }
}

fun Schedule.occursOn(date: LocalDate): Boolean {
    if (date.isBefore(startDate)) return false
    if (repeatUntil != null && date.isAfter(repeatUntil)) return false

    return when (recurrence) {
        Recurrence.NONE -> date == startDate
        Recurrence.DAILY -> true
        Recurrence.WEEKDAYS -> date.dayOfWeek.value in DayOfWeek.MONDAY.value..DayOfWeek.FRIDAY.value
        Recurrence.WEEKLY -> {
            val selected = weekdayMask and (1 shl (date.dayOfWeek.value - 1)) != 0
            val startWeek = startDate.with(DayOfWeek.MONDAY)
            val targetWeek = date.with(DayOfWeek.MONDAY)
            val weeksApart = ChronoUnit.WEEKS.between(startWeek, targetWeek)
            selected && weeksApart >= 0
        }
        Recurrence.MONTHLY -> date.dayOfMonth == startDate.dayOfMonth
        Recurrence.YEARLY -> date.month == startDate.month && date.dayOfMonth == startDate.dayOfMonth
    }
}

fun Schedule.occurrenceOn(date: LocalDate, exception: ScheduleException? = null): ScheduleOccurrence? {
    if (!occursOn(date) || exception?.isCancelled == true) return null
    return ScheduleOccurrence(
        scheduleId = id,
        occurrenceDate = date,
        title = exception?.title ?: title,
        description = exception?.description ?: description,
        startMinute = exception?.startMinute ?: startMinute,
        endMinute = exception?.endMinute ?: endMinute,
        recurrence = recurrence,
        category = exception?.category ?: category,
        isAllDay = exception?.isAllDay ?: isAllDay,
        reminderMinutesBefore = exception?.reminderMinutesBefore ?: reminderMinutesBefore,
        isException = exception != null
    )
}

fun Schedule.displayTimeRange(): String = if (isAllDay) "All day" else "${formatMinute(startMinute)} – ${formatMinute(endMinute)}"

fun formatMinute(minuteOfDay: Int): String {
    val safe = minuteOfDay.coerceIn(0, 1439)
    val hour = safe / 60
    val minute = safe % 60
    val displayHour = when (val value = hour % 12) { 0 -> 12; else -> value }
    val period = if (hour < 12) "AM" else "PM"
    return "%d:%02d %s".format(displayHour, minute, period)
}

fun formatDuration(startMinute: Int, endMinute: Int): String {
    val duration = (endMinute - startMinute).coerceAtLeast(0)
    val hours = duration / 60
    val minutes = duration % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}

fun weekdayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

fun Schedule.recurrenceSummary(): String = when (recurrence) {
    Recurrence.NONE -> "One time"
    Recurrence.DAILY -> "Every day"
    Recurrence.WEEKDAYS -> "Every weekday"
    Recurrence.WEEKLY -> {
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            .filterIndexed { index, _ -> weekdayMask and (1 shl index) != 0 }
        if (names.isEmpty()) "Weekly" else "Every ${names.joinToString(", ")}"
    }
    Recurrence.MONTHLY -> "Monthly"
    Recurrence.YEARLY -> "Yearly"
}

fun Schedule.nextOccurrenceOnOrAfter(date: LocalDate, searchDays: Long = 3660): LocalDate? {
    val first = if (date.isBefore(startDate)) startDate else date
    for (offset in 0..searchDays) {
        val candidate = first.plusDays(offset)
        if (occursOn(candidate)) return candidate
        if (repeatUntil != null && candidate.isAfter(repeatUntil)) return null
    }
    return null
}
