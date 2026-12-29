@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlin.time.Duration.Companion.seconds
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AppKit.NSApplicationDidChangeScreenParametersNotification
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceActiveSpaceDidChangeNotification
import platform.AppKit.NSWorkspaceDidActivateApplicationNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue

/** macOS moves a full-screen app in and out for about this long after it says so. */
private val MOVE_OF_A_SPACE = 1.seconds

/** The displays that are connected at the moment, the main one first. */
class Displays(private val scope: CoroutineScope) {
    private var all = Display.all()

    /** The one with the notch, or null while the MacBook is closed. */
    val home: Display? get() = all.firstOrNull { it.notch != null }

    /** Whether an app has [home] for itself. */
    var isHomeFullScreen = false
        private set

    /** Null while no display is connected. */
    fun at(x: Double, y: Double): Display? =
        all.firstOrNull { it.area.contains(x, y) } ?: all.firstOrNull()

    /**
     * @param onChange displays came, went or moved.
     * @param onSpaceChange another app or space is in front.
     */
    fun watch(onChange: () -> Unit, onSpaceChange: () -> Unit) {
        fun check() {
            val mainHeight = all.firstOrNull()?.area?.height
            isHomeFullScreen =
                mainHeight != null && home?.isFullScreen(windowsOnScreen(mainHeight)) == true
            onSpaceChange()
        }

        fun checkTwice() {
            check()
            scope.launch {
                delay(MOVE_OF_A_SPACE)
                check()
            }
        }

        NSNotificationCenter.defaultCenter
            .on(NSApplicationDidChangeScreenParametersNotification) {
                // There are none for a moment while the last one is changed.
                all = Display.all().ifEmpty { all }
                onChange()
                checkTwice()
            }
        NSWorkspace.sharedWorkspace.notificationCenter.run {
            on(NSWorkspaceActiveSpaceDidChangeNotification, ::checkTwice)
            on(NSWorkspaceDidActivateApplicationNotification, ::checkTwice)
        }
        checkTwice()
    }
}

private fun NSNotificationCenter.on(name: String?, action: () -> Unit) {
    addObserverForName(name, `object` = null, queue = NSOperationQueue.mainQueue) { action() }
}
