package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.testing.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmOnMacTest {
    private val start = Instant.parse("2026-12-28T10:00:00Z")

    @Test
    fun onlyTheLastAlarmRings() = runTest {
        var rings = 0
        val alarm = AlarmOnMac(backgroundScope, FakeClock(start)) { rings++ }

        alarm.wakeAt(start + 5.minutes)
        alarm.wakeAt(start + 10.minutes)
        advanceTimeBy(9.minutes)
        assertEquals(0, rings)
        advanceTimeBy(1.hours)
        assertEquals(1, rings)
    }

    @Test
    fun aRingThatSetsTheNextAlarmIsNotCutOff() = runTest {
        var finished = 0
        lateinit var alarm: AlarmOnMac
        alarm = AlarmOnMac(backgroundScope, FakeClock(start)) {
            if (finished == 0) alarm.wakeAt(start + 1.hours)
            delay(1.minutes)
            finished++
        }

        alarm.wakeAt(start + 5.minutes)
        advanceTimeBy(10.minutes)
        assertEquals(1, finished)
        advanceTimeBy(2.hours)
        assertEquals(2, finished)
    }
}
