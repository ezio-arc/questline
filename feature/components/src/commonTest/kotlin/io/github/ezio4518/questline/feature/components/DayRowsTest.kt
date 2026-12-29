package io.github.ezio4518.questline.feature.components

import io.github.ezio4518.questline.core.model.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalTime

class DayRowsTest {
    private val settings = Settings(dayBoundary = LocalTime(4, 0), wake = LocalTime(8, 0))

    @Test
    fun theDayStartsAtTheLatestWhenTheUserWakesUp() {
        assertEquals(LocalTime(6, 0), settings.with(DayTime.BOUNDARY, LocalTime(6, 0)).dayBoundary)
        assertEquals(LocalTime(8, 0), settings.with(DayTime.BOUNDARY, LocalTime(9, 0)).dayBoundary)
    }

    @Test
    fun anEarlierWakeUpTakesTheStartOfTheDayAlong() {
        val early = settings.with(DayTime.WAKE, LocalTime(3, 0))
        assertEquals(LocalTime(3, 0), early.wake)
        assertEquals(LocalTime(3, 0), early.dayBoundary)
        assertEquals(LocalTime(4, 0), settings.with(DayTime.WAKE, LocalTime(9, 0)).dayBoundary)
    }
}
