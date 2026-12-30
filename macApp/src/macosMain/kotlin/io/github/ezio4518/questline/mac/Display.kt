@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AppKit.NSScreen
import platform.Foundation.NSMakeRect
import platform.Foundation.NSRect

/** Between the menu bar and the card on a display without a notch. */
private const val GAP = 8.0

/** A rectangle the way AppKit counts: in points, from the bottom left of the main display. */
data class Area(val x: Double, val y: Double, val width: Double, val height: Double) {
    val top: Double get() = y + height
    val middle: Double get() = x + width / 2

    /** The upper edge belongs to it, because a pointer that is pushed up stays exactly there. */
    fun contains(px: Double, py: Double): Boolean =
        px >= x && px <= x + width && py >= y && py <= top

    fun grownBy(margin: Double) =
        Area(x - margin, y - margin, width + 2 * margin, height + 2 * margin)

    fun widerBy(side: Double) = copy(x = x - side, width = width + 2 * side)

    /** A smaller one that hangs from the middle of the top. */
    fun atTop(width: Double, height: Double, gap: Double = 0.0) =
        Area(middle - width / 2, top - gap - height, width, height)

    /** The same place, for an [Area] that counts down from the top of the main display. */
    fun turnedOver(mainHeight: Double) = copy(y = mainHeight - top)

    fun toRect(): CValue<NSRect> = NSMakeRect(x, y, width, height)
}

/**
 * One display.
 *
 * @property notch null without one, as on most external displays.
 * @property menuBar the height of what macOS keeps free at the top.
 */
data class Display(val area: Area, val notch: Area?, val menuBar: Double) {
    /** Where the open panel is. */
    fun panel(width: Double, height: Double): Area =
        area.atTop(width, height, gap = if (notch == null) menuBar + GAP else 0.0)

    companion object {
        fun all(): List<Display> = NSScreen.screens.map { of(it as NSScreen) }

        private fun of(screen: NSScreen): Display {
            val area = screen.frame.toArea()
            val height = screen.safeAreaInsets.useContents { top }
            val left = screen.auxiliaryTopLeftArea.useContents { size.width }
            val right = screen.auxiliaryTopRightArea.useContents { size.width }
            val hasNotch = height > 0 && left > 0 && right > 0
            return Display(
                area = area,
                notch = if (hasNotch) {
                    Area(area.x + left, area.top - height, area.width - left - right, height)
                } else {
                    null
                },
                menuBar = area.top - screen.visibleFrame.toArea().top
            )
        }
    }
}

fun CValue<NSRect>.toArea(): Area =
    useContents { Area(origin.x, origin.y, size.width, size.height) }
