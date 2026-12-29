package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceScreensDidSleepNotification
import platform.AppKit.NSWorkspaceScreensDidWakeNotification

@OptIn(ExperimentalCoroutinesApi::class)
class WhileDisplayIsOnTest {
    private var runs = 0
    private var starts = 0

    /** Only this process hears of it. */
    private fun tell(name: String?) =
        NSWorkspace.sharedWorkspace.notificationCenter.postNotificationName(name!!, null)

    @Test
    fun theWorkStopsWithTheDisplayAndGoesOnWithIt() = runTest {
        val work = WhileDisplayIsOn(backgroundScope) {
            starts++
            runs++
            try {
                awaitCancellation()
            } finally {
                runs--
            }
        }
        work.start()
        runCurrent()
        assertEquals(1, runs)

        tell(NSWorkspaceScreensDidSleepNotification)
        runCurrent()
        assertEquals(0, runs)

        repeat(2) { tell(NSWorkspaceScreensDidWakeNotification) }
        runCurrent()
        assertEquals(1, runs)
        assertEquals(2, starts)
    }
}
