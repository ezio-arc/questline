package io.github.ezio4518.questline.mac

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceScreensDidSleepNotification
import platform.AppKit.NSWorkspaceScreensDidWakeNotification

/** Runs [work], and stops it while the display is off, because nobody can look then. */
internal class WhileDisplayIsOn(
    private val scope: CoroutineScope,
    private val work: suspend () -> Unit
) {
    private var running: Job? = null

    fun start() {
        NSWorkspace.sharedWorkspace.notificationCenter.run {
            on(NSWorkspaceScreensDidSleepNotification) { running?.cancel() }
            on(NSWorkspaceScreensDidWakeNotification, ::begin)
        }
        begin()
    }

    private fun begin() {
        running?.cancel()
        running = scope.launch { work() }
    }
}
