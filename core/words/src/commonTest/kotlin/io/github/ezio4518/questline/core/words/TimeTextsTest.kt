package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.words.ClockStyle.HOURS_12
import io.github.ezio4518.questline.core.words.ClockStyle.HOURS_24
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
        assertEquals("12:05 am", LocalTime(0, 5).text(HOURS_12))
        assertEquals("12:00 pm", LocalTime(12, 0).text(HOURS_12))
        assertEquals("7:30 pm", LocalTime(19, 30).text(HOURS_12))
    }

    @Test
    fun aRangeSaysAmOrPmOnce() {
        val two = LocalTime(14, 0)
        assertEquals("2:00 – 2:45 pm", timeRangeText(two, LocalTime(14, 45), HOURS_12))
        assertEquals(
            "11:30 am – 12:15 pm",
            timeRangeText(LocalTime(11, 30), LocalTime(12, 15), HOURS_12)
        )
        assertEquals("2:00 pm – 1:00 pm", timeRangeText(two, LocalTime(13, 0), HOURS_12))
    }

    @Test
    fun anEventOfTwoDaysSaysWhereTheRestIs() {
        val friday = LocalDate(2026, 12, 25)
        val saturday = LocalDate(2026, 12, 26)
        val start = friday.atTime(22, 0)
        val end = saturday.atTime(6, 0)
        assertEquals("10:00 pm – Sat 6:00 am", timesOn(friday, start, end))
        assertEquals("Until 6:00 am", timesOn(saturday, start, end))
        assertEquals("Until Sat 6:00 am", timesOn(friday, start.date(24), end))
        assertEquals("10:00 pm – 12:00 am", timesOn(friday, start, saturday.atTime(0, 0)))
        assertEquals("Until 12:00 am", timesOn(friday, start.date(24), saturday.atTime(0, 0)))
        assertEquals("10:00 – 11:00 pm", timesOn(friday, start, friday.atTime(23, 0)))
        assertEquals(
            "Sat 1:00 – 2:00 am",
            timesOn(friday, saturday.atTime(1, 0), saturday.atTime(2, 0))
        )
    }

    @Test
    fun aReminderInTheNightNamesItsRealDay() {
        val friday = AppDay(LocalDate(2026, 12, 25), startsAt = LocalTime(4, 0))
        assertEquals("Sat 12:00 am", LocalTime(0, 0).textOn(friday, HOURS_12))
        assertEquals("Sat 3:59 am", LocalTime(3, 59).textOn(friday, HOURS_12))
        assertEquals("4:00 am", LocalTime(4, 0).textOn(friday, HOURS_12))
        assertEquals("7:00 pm", LocalTime(19, 0).textOn(friday, HOURS_12))
        val earlier = friday.copy(startsAt = LocalTime(2, 0))
        assertEquals("3:00 am", LocalTime(3, 0).textOn(earlier, HOURS_12))
        assertEquals("3:00 am", LocalTime(3, 0).textOn(null, HOURS_12))
    }

    @Test
    fun with24HoursNothingSaysAmOrPm() {
        val friday = LocalDate(2026, 12, 25)
        val saturday = LocalDate(2026, 12, 26)
        val start = friday.atTime(22, 0)
        assertEquals("00:05", LocalTime(0, 5).text(HOURS_24))
        assertEquals("19:30", LocalTime(19, 30).text(HOURS_24))
        assertEquals("09:00 – 09:45", timeRangeText(LocalTime(9, 0), LocalTime(9, 45), HOURS_24))
        assertEquals(
            "22:00 – Sat 06:00",
            eventTimeText(start, saturday.atTime(6, 0), friday, HOURS_24)
        )
        assertEquals(
            "Sat 03:00",
            LocalTime(3, 0).textOn(AppDay(friday, startsAt = LocalTime(4, 0)), HOURS_24)
        )
        assertEquals("Standup at 19:30", standupAt(LocalTime(19, 30), HOURS_24))
        assertEquals("Standup at 7:30 pm", standupAt(LocalTime(19, 30), HOURS_12))
        assertEquals("Backed up today, 22:00", backedUpText(start, friday, HOURS_24))
    }

    private fun timesOn(day: LocalDate, start: LocalDateTime, end: LocalDateTime) =
        eventTimeText(start, end, day, HOURS_12)

    private fun standupAt(start: LocalTime, style: ClockStyle) =
        GenZWords.notices.eventSoon("Standup", start, style)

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
