package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.testing.FakeStopSource
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.test.runTest

class RemoteStopsTest {
    private val settings = InMemorySettingsRepository(AppSettings(shareUsage = true))
    private val source = FakeStopSource()
    private val time = TestTimeSource()
    private val stops = RemoteStops(settings, source, time)

    @Test
    fun onlyTheNamedPartStops() = runTest {
        source.stopped.value = setOf(Stoppable.PANEL)

        assertTrue(stops.isStopped(Stoppable.PANEL))
        assertFalse(stops.isStopped(Stoppable.SYNC))
    }

    @Test
    fun nothingIsAskedAndNothingStopsForAUserWhoSharesNothing() = runTest {
        source.stopped.value = setOf(Stoppable.PANEL)
        settings.settings.value = AppSettings(shareUsage = false)

        stops.refresh()

        assertEquals(0, source.questions)
        assertFalse(stops.isStopped(Stoppable.PANEL))
    }

    @Test
    fun anAnswerIsGoodForAnHour() = runTest {
        stops.refresh()
        time += 59.minutes
        stops.refresh()
        assertEquals(1, source.questions)

        time += 1.minutes
        stops.refresh()
        assertEquals(2, source.questions)
    }

    @Test
    fun withoutAnAnswerItAsksAgainAfterAMinute() = runTest {
        source.isOnline = false
        stops.refresh()
        time += 59.seconds
        stops.refresh()
        assertEquals(1, source.questions)

        time += 1.seconds
        stops.refresh()
        assertEquals(2, source.questions)
    }
}
