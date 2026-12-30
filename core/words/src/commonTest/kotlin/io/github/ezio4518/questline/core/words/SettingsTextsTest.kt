package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.rules.Now
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class SettingsTextsTest {
    private val texts = GenZWords.settings

    @Test
    fun anotherStartOfTheDaySaysWhichDayItIsThen() {
        val early = Now(Instant.parse("2026-12-25T03:00:00Z"), TimeZone.UTC, LocalTime(2, 0))
        val late = early.copy(dayBoundary = LocalTime(4, 0))
        val texts = ClassicWords.settings

        assertEquals(
            "This ends the day now, and Friday 25 Dec starts at once.",
            texts.anotherDay(now = late, then = early, ClockStyle.HOURS_12)
        )
        assertEquals(
            "This goes back to Thursday 24 Dec, and the next day starts at 4:00 am.",
            texts.anotherDay(now = early, then = late, ClockStyle.HOURS_12)
        )
        assertContains(texts.anotherDay(now = early, then = late, ClockStyle.HOURS_24), "at 04:00.")
    }

    @Test
    fun aPhoneSaysThatCrashReportsGoAlong() {
        assertContains(texts.shareUsageDetail(isPhone = true), "Crash reports go along")
    }

    @Test
    fun aMacSaysThatItSendsNone() {
        val detail = texts.shareUsageDetail(isPhone = false)
        assertContains(detail, "sends no crash reports")
        assertFalse("phone" in detail, detail)
    }
}
