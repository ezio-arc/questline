package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PanelSwitchTest {
    private val settings = InMemorySettingsRepository(
        AppSettings(shareUsage = true, panel = PanelSettings(isOn = true))
    )
    private val heard = mutableListOf<Boolean>()

    /** Stops the panel, but the answer takes [wait]. */
    private class SlowStops(private val wait: Duration) : StopSource {
        override val stopped = MutableStateFlow(emptySet<Stoppable>())

        override suspend fun refresh(): Boolean {
            delay(wait)
            stopped.value = setOf(Stoppable.PANEL)
            return true
        }
    }

    private fun TestScope.follow(wait: Duration) {
        val stops = RemoteStops(settings, SlowStops(wait))
        backgroundScope.launch { panelSwitch(settings, stops).collect { heard += it } }
        runCurrent()
    }

    @Test
    fun aNewStopComesBeforeThePanelStarts() = runTest {
        follow(wait = 2.seconds)
        assertEquals(emptyList<Boolean>(), heard)

        advanceTimeBy(10.seconds)

        assertEquals(listOf(false), heard)
    }

    @Test
    fun aSlowAnswerHoldsThePanelBackOnlyForAMoment() = runTest {
        follow(wait = 8.seconds)
        advanceTimeBy(4.seconds)
        assertEquals(listOf(true), heard)

        advanceTimeBy(10.seconds)

        assertEquals(listOf(true, false), heard)
    }
}
