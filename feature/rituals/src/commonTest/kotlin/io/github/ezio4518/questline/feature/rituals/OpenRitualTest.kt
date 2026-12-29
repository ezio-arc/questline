package io.github.ezio4518.questline.feature.rituals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class OpenRitualTest {
    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2026-12-24T23:00:00Z"))
    private val saved = SavedStateHandle()
    private lateinit var quests: Quests
    private lateinit var rituals: OpenRitual

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun runOpen(test: suspend TestScope.() -> Unit) = runTest(main) {
        quests = testQuests(InMemoryTaskRepository(), backgroundScope, clock)
        rituals = OpenRitual(saved, quests)
        try {
            test()
        } finally {
            rituals.viewModelScope.cancel()
        }
    }

    private fun TestScope.wait(time: Duration) {
        clock.instant += time
        advanceTimeBy(1.minutes)
        runCurrent()
    }

    @Test
    fun aRitualClosesWithItsDay() = runOpen {
        rituals.show(Ritual.WRAP_UP)
        runCurrent()

        wait(4.hours)
        assertEquals(Ritual.WRAP_UP, rituals.ritual.value)

        wait(2.hours)
        assertNull(rituals.ritual.value)
    }

    @Test
    fun itAlsoClosesWhenTheSystemHadClosedTheApp() = runOpen {
        rituals.show(Ritual.WRAP_UP)
        runCurrent()
        rituals.viewModelScope.cancel()

        clock.instant += 10.hours
        rituals = OpenRitual(saved, quests)
        runCurrent()

        assertNull(rituals.ritual.value)
    }

    @Test
    fun theRitualOfTheNewDayStaysOpen() = runOpen {
        rituals.show(Ritual.WRAP_UP)
        runCurrent()
        clock.instant += 10.hours

        rituals.show(Ritual.LOCK_IN)
        wait(1.hours)

        assertEquals(Ritual.LOCK_IN, rituals.ritual.value)
    }
}
