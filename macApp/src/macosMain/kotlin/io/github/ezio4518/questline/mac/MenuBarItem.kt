@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.words.MacTexts
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.AppKit.NSApplication
import platform.AppKit.NSBezierPath
import platform.AppKit.NSColor
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSEventModifierFlagOption
import platform.AppKit.NSImage
import platform.AppKit.NSLineCapStyleRound
import platform.AppKit.NSMenu
import platform.AppKit.NSMenuItem
import platform.AppKit.NSSquareStatusItemLength
import platform.AppKit.NSStatusBar
import platform.Foundation.NSMakePoint
import platform.Foundation.NSMakeSize
import platform.Foundation.NSSelectorFromString
import platform.darwin.NSObject

private const val ICON = 18.0
private const val LINE = 2.0
private const val RADIUS = 5.5
private const val TAIL_STARTS = 10.5
private const val TAIL_ENDS = 14.5

/** Where the ring of the Q is open for its tail, in degrees. */
private const val RING_STARTS = -12.0
private const val RING_ENDS = 282.0

/** The way to the app without the notch. */
class MenuBarItem(
    private val onNotchOpen: () -> Unit,
    private val onCopiedAdd: () -> Unit,
    private val onAppOpen: () -> Unit,
    private val onSettingsOpen: () -> Unit
) : NSObject() {
    private val item = NSStatusBar.systemStatusBar.statusItemWithLength(NSSquareStatusItemLength)
    private val panelEntry = entry(title = "", "openNotch", "q").withHotKey()

    init {
        item.button?.image = icon()
        item.button?.toolTip = "Questline"
        item.menu = NSMenu().apply {
            // They only show the shortcuts. The keys work through registerHotKeys.
            addItem(panelEntry)
            addItem(entry(MacTexts.ADD_COPIED, "addCopied", "v").withHotKey())
            addItem(entry(MacTexts.OPEN, "openApp", ""))
            addItem(entry(MacTexts.SETTINGS, "openSettings", ""))
            addItem(NSMenuItem.separatorItem())
            addItem(entry(MacTexts.QUIT, "quit", ""))
        }
    }

    /** The panel is no notch on a Mac that has none. */
    fun follow(hasNotch: Boolean) {
        panelEntry.title = MacTexts.openPanel(hasNotch)
    }

    private fun entry(title: String, action: String, key: String) =
        NSMenuItem(title, NSSelectorFromString(action), key).also { it.target = this }

    private fun NSMenuItem.withHotKey() = apply {
        keyEquivalentModifierMask = NSEventModifierFlagControl or NSEventModifierFlagOption
    }

    @ObjCAction
    fun openNotch() = onNotchOpen()

    @ObjCAction
    fun addCopied() = onCopiedAdd()

    @ObjCAction
    fun openApp() = onAppOpen()

    @ObjCAction
    fun openSettings() = onSettingsOpen()

    @ObjCAction
    fun quit() = NSApplication.sharedApplication.terminate(null)

    /** The Q of the app icon. As a template, macOS gives it the colour of the menu bar. */
    private fun icon(): NSImage = NSImage.imageWithSize(NSMakeSize(ICON, ICON), flipped = false) {
        NSColor.blackColor.setStroke()
        NSBezierPath().apply {
            lineWidth = LINE
            lineCapStyle = NSLineCapStyleRound
            appendBezierPathWithArcWithCenter(
                center = NSMakePoint(ICON / 2, ICON / 2),
                radius = RADIUS,
                startAngle = RING_STARTS,
                endAngle = RING_ENDS
            )
            moveToPoint(NSMakePoint(TAIL_STARTS, ICON - TAIL_STARTS))
            lineToPoint(NSMakePoint(TAIL_ENDS, ICON - TAIL_ENDS))
            stroke()
        }
        true
    }.apply { setTemplate(true) }
}
