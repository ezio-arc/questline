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
import platform.Foundation.NSMakeSize

private val WIDTH = NOTCH_PANEL.width.value.toDouble()
private val HEIGHT = NOTCH_PANEL.height.value.toDouble()

/** The one window of the notch. It has the size of the open panel all the time, and is clear. */
class NotchWindow(onKey: (NSEvent) -> Boolean, content: @Composable (NotchPlace) -> Unit) {
    private var place by mutableStateOf(NotchPlace(notch = null))
    private val panel = ComposePanel(NSMakeSize(WIDTH, HEIGHT), onKey) { content(place) }

    /** Where the open panel is. Null until it is first shown. */
    var area: Area? = null
        private set

    val hasKeys: Boolean get() = panel.window.keyWindow

    /** Puts the window there. Clicks still go to what is below it. */
    fun show(display: Display) {
        val area = display.panel(WIDTH, HEIGHT).also { area = it }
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
        if (hasKeys) {
            // Only a window that goes away gives the keys back to the app in front.
            panel.window.orderOut(null)
            panel.window.orderFrontRegardless()
        }
    }
}
