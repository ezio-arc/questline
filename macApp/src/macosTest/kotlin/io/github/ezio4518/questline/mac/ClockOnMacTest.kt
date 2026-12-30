package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.words.ClockStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import platform.Foundation.NSLocale

class ClockOnMacTest {
    private fun styleIn(locale: String) = clockStyleOf(NSLocale(locale))

    @Test
    fun theClockFollowsTheRegion() {
        assertEquals(ClockStyle.HOURS_12, styleIn("en_US"))
        assertEquals(ClockStyle.HOURS_12, styleIn("en_IN"))
        assertEquals(ClockStyle.HOURS_24, styleIn("en_GB"))
        assertEquals(ClockStyle.HOURS_24, styleIn("de_DE"))
    }

    @Test
    fun theSwitchInTheSystemSettingsWins() {
        assertEquals(ClockStyle.HOURS_24, styleIn("en_US@hours=h23"))
        assertEquals(ClockStyle.HOURS_12, styleIn("de_DE@hours=h12"))
    }
}
