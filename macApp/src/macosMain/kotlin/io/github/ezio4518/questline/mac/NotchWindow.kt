@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.panel.NOTCH_PANEL
import io.github.ezio4518.questline.feature.panel.NotchPlace
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSEvent
import platform.AppKit.NSWorkspace
import platform.AppKit.accessibilityDisplayShouldReduceMotion

/** The one window of the notch. It has the size of the open panel all the time, and is clear. */
class NotchWindow(
    display: Display,
    onKey: (NSEvent) -> Boolean,
    content: @Composable (NotchPlace) -> Unit
) {
    private var place by mutableStateOf(NotchPlace(notch = null))
    private val panel = ComposePanel(display.panel().toRect(), onKey) { content(place) }

    /** Where the open panel is. */
    var area = display.panel()
        private set

    /** Puts the window there. Clicks still go to what is below it. */
    fun show(display: Display) {
        area = display.panel()
        place = NotchPlace(
            notch = display.notch?.let { DpSize(it.width.dp, it.height.dp) },
            reducesMotion = NSWorkspace.sharedWorkspace.accessibilityDisplayShouldReduceMotion
        )
        panel.window.setFrame(area.toRect(), display = true)
        panel.window.orderFrontRegardless()
    }

    fun hide() = panel.window.orderOut(null)

    /** From now on, clicks are for the panel. Keys come with the first click, or [takeKeys]. */
    fun use() {
        panel.isInUse = true
    }

    fun takeKeys() = panel.window.makeKeyWindow()

    fun stopUse() {
        panel.isInUse = false
        if (panel.window.keyWindow) {
            // Only a window that goes away gives the keys back to the app in front.
            panel.window.orderOut(null)
            panel.window.orderFrontRegardless()
        }
    }

    private fun Display.panel() =
        panel(NOTCH_PANEL.width.value.toDouble(), NOTCH_PANEL.height.value.toDouble())
}
