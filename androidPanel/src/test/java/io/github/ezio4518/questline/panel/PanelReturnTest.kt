package io.github.ezio4518.questline.panel

import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.testing.FakeStopSource
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelReturnTest {
    private val settings = InMemorySettingsRepository(
        AppSettings(shareUsage = true, panel = PanelSettings(isOn = true))
    )
    private val source = FakeStopSource()
    private val phone = FakePast()
    private val life = PanelLife(FakeMemory(), phone)
    private val panel = FakeSwitch()
    private val refusals = mutableListOf<Refusal>()
    private val back = PanelReturn(settings, RemoteStops(settings, source), life, panel) {
        refusals += it
    }

    @Test
    fun aPanelThatIsAwayComesBack() = runTest {
        back.bringBack()
        assertEquals(1, panel.starts)
    }

    @Test
    fun itStaysAwayWhileWeStoppedIt() = runTest {
        source.stopped.value = setOf(Stoppable.PANEL)
        back.bringBack()
        assertEquals(0, panel.starts)
        source.stopped.value = emptySet()
        back.bringBack()
        assertEquals(1, panel.starts)
    }

    @Test
    fun itStaysAwayWhenTheUserDoesNotWantIt() = runTest {
        settings.update { it.copy(panel = PanelSettings(isOn = false)) }
        back.bringBack()
        settings.update { it.copy(panel = PanelSettings(isOn = true)) }
        panel.isAllowed = false
        back.bringBack()
        panel.isAllowed = true
        life.begin(isOpenedByUser = true)
        phone.end(Ending.USER)
        back.bringBack()
        assertEquals(0, panel.starts)
    }

    @Test
    fun aRunningPanelIsNotStartedAgain() = runTest {
        panel.isRunning = true
        back.bringBack()
        assertEquals(0, panel.starts)
    }

    @Test
    fun aRefusedStartIsToldAndDoesNotCrash() = runTest {
        panel.isRefused = true
        back.bringBack()
        back.bringBack()
        val expected = listOf(
            Refusal(wasPaused = false, isNew = true),
            Refusal(wasPaused = false, isNew = false)
        )
        assertEquals(expected, refusals)
    }

    @Test
    fun aRefusalAfterOurOwnStopSaysSo() = runTest {
        source.stopped.value = setOf(Stoppable.PANEL)
        back.bringBack()
        source.stopped.value = emptySet()
        panel.isRefused = true
        back.bringBack()
        assertEquals(listOf(Refusal(wasPaused = true, isNew = true)), refusals)
    }

    private class FakeSwitch : PanelSwitch {
        override var isRunning = false
        override var isAllowed = true
        var isRefused = false
        var starts = 0

        override fun start() {
            check(!isRefused)
            starts++
        }
    }
}
