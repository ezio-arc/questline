package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.info
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CrashReportsTest {
    private enum class Event { APP_OPENED, SAVE_FAILED }

    private class FakeCrashService : CrashService {
        override var isOn = false
        val waiting = mutableListOf<String?>()

        override fun log(line: String) {
            waiting += line
        }

        override fun record(crash: Throwable) {
            waiting += crash.message
        }

        override fun deleteUnsent() = waiting.clear()
    }

    private val service = FakeCrashService()
    private val settings = InMemorySettingsRepository()
    private val logcat = mutableListOf<LogEntry>()
    private val logger = CrashReports(service).loggerAbove { logcat += it }

    private fun runStarted(test: suspend TestScope.() -> Unit) = runTest {
        CrashReports(service).startIn(backgroundScope, settings)
        runCurrent()
        test()
    }

    private suspend fun TestScope.share(isAgreed: Boolean) {
        settings.update { it.copy(shareUsage = isAgreed) }
        runCurrent()
    }

    private fun fail() = logger.error(Event.SAVE_FAILED, IllegalStateException("Submit visa form"))

    @Test
    fun nothingIsReportedBeforeAYes() = runStarted {
        fail()

        assertFalse(service.isOn)
        assertEquals(emptyList<String>(), service.waiting)
    }

    @Test
    fun anErrorIsReportedWithTheLinesBeforeItAndWithoutItsMessage() = runStarted {
        share(true)

        logger.debug(Event.APP_OPENED)
        logger.info(Event.APP_OPENED)
        fail()

        assertEquals(
            listOf("APP_OPENED", "SAVE_FAILED", "java.lang.IllegalStateException"),
            service.waiting
        )
    }

    @Test
    fun aNoDeletesWhatWaitsAndKeepsNothingNew() = runStarted {
        share(true)
        fail()

        share(false)
        fail()

        assertEquals(emptyList<String>(), service.waiting)
        assertEquals(2, logcat.size)
    }
}
