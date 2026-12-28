@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGWindowListCopyWindowInfo
import platform.CoreGraphics.kCGNullWindowID
import platform.CoreGraphics.kCGWindowListOptionOnScreenOnly
import platform.Foundation.CFBridgingRelease

/** The levels at which macOS puts the windows of apps and the Dock. */
private const val APPS = 0
private const val DOCK = 20

/** A window of any app. Its level says what is above what. */
data class OtherWindow(val level: Int, val area: Area)

/**
 * Whether an app has this display for itself. macOS has no answer of its own for other apps, but
 * the Dock's window is on each display that isn't in full screen, even while the Dock is hidden.
 */
fun Display.isFullScreen(windows: List<OtherWindow>): Boolean {
    val here = windows.filter { area.contains(it.area.middle, it.area.y + it.area.height / 2) }
    return here.none { it.level == DOCK } &&
        here.any {
            it.level == APPS &&
                it.area.width >= area.width &&
                it.area.height >= area.height - menuBar
        }
}

/**
 * What macOS tells about windows without a permission: no titles and no pictures.
 *
 * @param mainHeight of the main display. This list counts from its top, and everything else from
 * its bottom.
 */
fun windowsOnScreen(mainHeight: Double): List<OtherWindow> {
    val list = CGWindowListCopyWindowInfo(kCGWindowListOptionOnScreenOnly, kCGNullWindowID)
    return (CFBridgingRelease(list) as? List<*>).orEmpty().mapNotNull { window ->
        val facts = window as? Map<*, *>
        val bounds = facts?.get("kCGWindowBounds") as? Map<*, *>
        val level = (facts?.get("kCGWindowLayer") as? Number)?.toInt()
        if (bounds == null || level == null) null else OtherWindow(level, bounds.toArea(mainHeight))
    }
}

private fun Map<*, *>.toArea(mainHeight: Double): Area {
    fun number(name: String) = (get(name) as? Number)?.toDouble() ?: 0.0
    val height = number("Height")
    return Area(number("X"), mainHeight - number("Y") - height, number("Width"), height)
}
