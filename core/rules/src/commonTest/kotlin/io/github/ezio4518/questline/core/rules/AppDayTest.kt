package io.github.ezio4518.questline.core.rules

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class AppDayTest {
    private val friday = LocalDate(2026, 12, 25)
    private val saturday = LocalDate(2026, 12, 26)
    private val start = LocalTime(4, 0)

    private val dates = mapOf(
        LocalTime(0, 0) to saturday,
        LocalTime(3, 59) to saturday,
        start to friday,
        LocalTime(4, 1) to friday,
        LocalTime(23, 59) to friday
    )

    @Test
    fun aTimeBeforeTheStartIsInTheNightAfterTheDay() {
        for ((time, date) in dates) {
            assertEquals(date, AppDay(friday, start).dateAt(time), "$time")
        }
    }

    @Test
    fun aReminderRingsOnThatDate() {
        val now = Now(Instant.parse("2026-12-24T18:00:00Z"), TimeZone.UTC, start)
        for ((time, date) in dates) {
            assertEquals(Instant.parse("${date}T$time:00Z"), now.instantAt(friday, time))
        }
    }
}
