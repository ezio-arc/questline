package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.rules.AppDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

class TimeTextsTest {
    @Test
    fun midnightAndNoonAreTwelve() {
        assertEquals("12:05 am", LocalTime(0, 5).text())
        assertEquals("12:00 pm", LocalTime(12, 0).text())
        assertEquals("7:30 pm", LocalTime(19, 30).text())
    }

    @Test
    fun aRangeSaysAmOrPmOnce() {
        assertEquals("2:00 – 2:45 pm", timeRangeText(LocalTime(14, 0), LocalTime(14, 45)))
        assertEquals("11:30 am – 12:15 pm", timeRangeText(LocalTime(11, 30), LocalTime(12, 15)))
        assertEquals("2:00 pm – 1:00 pm", timeRangeText(LocalTime(14, 0), LocalTime(13, 0)))
    }

    @Test
    fun anEventOfTwoDaysSaysWhereTheRestIs() {
        val friday = LocalDate(2026, 12, 25)
        val saturday = LocalDate(2026, 12, 26)
        val start = friday.atTime(22, 0)
        val end = saturday.atTime(6, 0)
        assertEquals("10:00 pm – Sat 6:00 am", eventTimeText(start, end, friday))
        assertEquals("Until 6:00 am", eventTimeText(start, end, saturday))
        assertEquals("Until Sat 6:00 am", eventTimeText(start.date(24), end, friday))
        assertEquals("10:00 pm – 12:00 am", eventTimeText(start, saturday.atTime(0, 0), friday))
        assertEquals("Until 12:00 am", eventTimeText(start.date(24), saturday.atTime(0, 0), friday))
        assertEquals("10:00 – 11:00 pm", eventTimeText(start, friday.atTime(23, 0), friday))
        assertEquals(
            "Sat 1:00 – 2:00 am",
            eventTimeText(saturday.atTime(1, 0), saturday.atTime(2, 0), friday)
        )
    }

    @Test
    fun aReminderInTheNightNamesItsRealDay() {
        val friday = AppDay(LocalDate(2026, 12, 25), startsAt = LocalTime(4, 0))
        assertEquals("Sat 12:00 am", LocalTime(0, 0).textOn(friday))
        assertEquals("Sat 3:59 am", LocalTime(3, 59).textOn(friday))
        assertEquals("4:00 am", LocalTime(4, 0).textOn(friday))
        assertEquals("7:00 pm", LocalTime(19, 0).textOn(friday))
        assertEquals("3:00 am", LocalTime(3, 0).textOn(friday.copy(startsAt = LocalTime(2, 0))))
        assertEquals("3:00 am", LocalTime(3, 0).textOn(null))
    }

    private fun LocalDateTime.date(day: Int) = LocalDate(2026, 12, day).atTime(time)

    @Test
    fun datesNearTodayHaveAName() {
        val today = LocalDate(2026, 12, 31)
        assertEquals("Thursday 31 Dec", today.longText())
        assertEquals("Today", today.textSeenFrom(today))
        assertEquals("Tomorrow", LocalDate(2027, 1, 1).textSeenFrom(today))
        assertEquals("Sat 2 Jan", LocalDate(2027, 1, 2).textSeenFrom(today))
    }

    @Test
    fun aDayFarAwayHasItsYear() {
        val today = LocalDate(2026, 12, 24)
        assertEquals("4 Jan", LocalDate(2027, 1, 4).shortText(today))
        assertEquals("4 Jan 2028", LocalDate(2028, 1, 4).shortText(today))
        assertEquals("Fri 31 Dec 2032", LocalDate(2032, 12, 31).textSeenFrom(today))
        assertEquals("1 Jan", LocalDate(2026, 1, 1).shortText(today))
    }

    @Test
    fun repeats() {
        val all = DayOfWeek.entries.toSet()
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        assertEquals("Every day", RepeatRule(all).text())
        assertEquals("Weekdays", RepeatRule(all - weekend).text())
        assertEquals("Every Monday", RepeatRule(setOf(DayOfWeek.MONDAY)).text())
        assertEquals("Every Saturday, Sunday", RepeatRule(weekend).text())
    }

    @Test
    fun lengths() {
        assertEquals("45m", minutesText(45))
        assertEquals("1h", minutesText(60))
        assertEquals("3h 25m free today", freeTimeText(3.hours + 25.minutes))
        assertEquals("0m free today", freeTimeText(0.minutes))
    }

    @Test
    fun theCountdownStartsInTheLastHour() {
        assertNull(countdownText(1.hours))
        assertEquals("in 59 min", countdownText(1.hours - 1.seconds))
        assertEquals("in 1 min", countdownText(1.minutes))
        assertEquals("Now", countdownText(59.seconds))
        assertEquals("Now", countdownText((-10).minutes))
    }
}
