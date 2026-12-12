package com.dayline.calendar.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ScheduleRecurrenceTest {
    private val monday = LocalDate.of(2026, 12, 7)

    @Test
    fun oneTimeScheduleOnlyOccursOnItsStartDate() {
        val schedule = sample(Recurrence.NONE)
        assertTrue(schedule.occursOn(monday))
        assertFalse(schedule.occursOn(monday.plusDays(7)))
    }

    @Test
    fun dailyScheduleRepeatsAfterItsStartDate() {
        val schedule = sample(Recurrence.DAILY)
        assertTrue(schedule.occursOn(monday.plusDays(1)))
        assertFalse(schedule.occursOn(monday.minusDays(1)))
    }

    @Test
    fun weekdaysExcludeSaturdayAndSunday() {
        val schedule = sample(Recurrence.WEEKDAYS)
        assertTrue(schedule.occursOn(monday.plusDays(4)))
        assertFalse(schedule.occursOn(monday.plusDays(5)))
        assertFalse(schedule.occursOn(monday.plusDays(6)))
    }

    @Test
    fun weeklyScheduleUsesSelectedDays() {
        val mask = weekdayBit(DayOfWeek.MONDAY) or weekdayBit(DayOfWeek.FRIDAY)
        val schedule = sample(Recurrence.WEEKLY).copy(weekdayMask = mask)
        assertTrue(schedule.occursOn(monday.plusDays(7)))
        assertTrue(schedule.occursOn(monday.plusDays(11)))
        assertFalse(schedule.occursOn(monday.plusDays(9)))
    }

    @Test
    fun repeatUntilIsInclusive() {
        val schedule = sample(Recurrence.DAILY).copy(repeatUntil = monday.plusDays(2))
        assertTrue(schedule.occursOn(monday.plusDays(2)))
        assertFalse(schedule.occursOn(monday.plusDays(3)))
    }

    @Test
    fun monthlyScheduleSkipsMonthsWithoutTheOriginalDay() {
        val schedule = sample(Recurrence.MONTHLY).copy(startDate = LocalDate.of(2026, 1, 31))
        assertTrue(schedule.occursOn(LocalDate.of(2026, 3, 31)))
        assertFalse(schedule.occursOn(LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun oneOccurrenceCanBeOverriddenWithoutChangingItsSeries() {
        val schedule = sample(Recurrence.WEEKLY).copy(id = 12L, weekdayMask = weekdayBit(DayOfWeek.MONDAY))
        val occurrenceDate = monday.plusDays(7)
        val exception = ScheduleException(
            scheduleId = schedule.id,
            occurrenceDate = occurrenceDate,
            title = "Changed title",
            startMinute = 600,
            endMinute = 660
        )
        val occurrence = schedule.occurrenceOn(occurrenceDate, exception)
        assertEquals("Changed title", occurrence?.title)
        assertEquals(600, occurrence?.startMinute)
        assertEquals("Test", schedule.title)
        assertTrue(schedule.occursOn(monday.plusDays(14)))
    }

    @Test
    fun oneOccurrenceCanBeCancelledWithoutCancellingTheSeries() {
        val schedule = sample(Recurrence.DAILY).copy(id = 15L)
        val cancelledDate = monday.plusDays(2)
        val exception = ScheduleException(schedule.id, cancelledDate, isCancelled = true)
        assertNull(schedule.occurrenceOn(cancelledDate, exception))
        assertTrue(schedule.occurrenceOn(cancelledDate.plusDays(1)) != null)
    }

    @Test
    fun allDayReminderUsesNineAmAsItsReminderAnchor() {
        val occurrence = ScheduleOccurrence(
            scheduleId = 1L,
            occurrenceDate = monday,
            title = "Holiday",
            description = "",
            startMinute = 0,
            endMinute = 0,
            recurrence = Recurrence.NONE,
            category = ScheduleCategories.PERSONAL,
            isAllDay = true,
            reminderMinutesBefore = 30,
            isException = false
        )
        val expected = monday.atTime(LocalTime.of(8, 30)).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals(expected, occurrence.reminderAtMillis(ZoneId.of("UTC")))
    }

    private fun sample(recurrence: Recurrence) = Schedule(
        title = "Test",
        description = "",
        startDate = monday,
        startMinute = 570,
        endMinute = 630,
        recurrence = recurrence,
        weekdayMask = weekdayBit(DayOfWeek.MONDAY)
    )
}
