package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.testing.FakeStopSource
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingSwitchTest {
    private val settings = InMemorySettingsRepository()
    private val source = FakeStopSource()
    private val stops = RemoteStops(settings, source)

    private suspend fun isOn() = recordingSwitch(settings, stops).first()

    @Test
    fun aRecordingNeedsBothSwitches() = runTest {
        val answers = listOf(false, true).flatMap { shares ->
            listOf(false, true).map { records ->
                settings.update { AppSettings(shareUsage = shares, recordScreens = records) }
                isOn()
            }
        }
        assertEquals(listOf(false, false, false, true), answers)
    }

    @Test
    fun aStopFromAfarEndsIt() = runTest {
        settings.update { AppSettings(shareUsage = true, recordScreens = true) }
        assertTrue(isOn())

        source.stopped.value = setOf(Stoppable.RECORDING)

        assertFalse(isOn())
    }
}
