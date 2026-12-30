package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.rules.Now
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class SettingsTextsTest {
    @Test
    fun anotherStartOfTheDaySaysWhichDayItIsThen() {
        val early = Now(Instant.parse("2026-12-25T03:00:00Z"), TimeZone.UTC, LocalTime(2, 0))
        val late = early.copy(dayBoundary = LocalTime(4, 0))
        val texts = ClassicWords.settings

        assertEquals(
            "This ends the day now, and Friday 25 Dec starts at once.",
            texts.anotherDay(now = late, then = early)
        )
        assertEquals(
            "This goes back to Thursday 24 Dec, and the next day starts at 4:00 am.",
            texts.anotherDay(now = early, then = late)
        )
    }
}
