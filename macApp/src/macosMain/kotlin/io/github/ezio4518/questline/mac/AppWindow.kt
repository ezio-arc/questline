@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSAppearance
import platform.AppKit.NSAppearanceNameAqua
import platform.AppKit.NSAppearanceNameDarkAqua
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy
import platform.AppKit.NSBackingStoreBuffered
import platform.AppKit.NSColor
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowDelegateProtocol
import platform.AppKit.NSWindowStyleMaskClosable
import platform.AppKit.NSWindowStyleMaskMiniaturizable
import platform.AppKit.NSWindowStyleMaskResizable
import platform.AppKit.NSWindowStyleMaskTitled
import platform.Foundation.NSMakeRect
import platform.Foundation.NSMakeSize
import platform.Foundation.NSNotification
import platform.darwin.NSObject

private const val NAME = "Questline"
private const val WIDTH = 860.0
private const val HEIGHT = 720.0
private const val LEAST_WIDTH = 420.0
private const val LEAST_HEIGHT = 520.0

/**
 * The whole app. Questline is in the Dock only while this window is open.
 *
 * @param onLook the user came to this window.
 * @param onLeave the user went to another one, or to another app.
 */
class AppWindow(
    private val onLook: () -> Unit,
    private val onLeave: () -> Unit,
    content: @Composable () -> Unit
) {
    val window = NSWindow(
        contentRect = NSMakeRect(0.0, 0.0, WIDTH, HEIGHT),
        styleMask = NSWindowStyleMaskTitled or
            NSWindowStyleMaskClosable or
            NSWindowStyleMaskMiniaturizable or
            NSWindowStyleMaskResizable,
        backing = NSBackingStoreBuffered,
        defer = true
    )
    private val host = ComposeHost(window, takesFirstClick = false, content = content)

    /** Also while it is in the Dock. */
    val isOpen get() = host.isShown

    // The window itself holds it only weakly.
    private val events = Events()

    init {
        window.apply {
            title = NAME
            releasedWhenClosed = false
            titlebarAppearsTransparent = true
            contentMinSize = NSMakeSize(LEAST_WIDTH, LEAST_HEIGHT)
            delegate = events
            center()
            // Replaces the place in the middle with the one that the user left it at.
            setFrameAutosaveName(NAME)
        }
    }

    fun show() {
        val app = NSApplication.sharedApplication
        app.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyRegular)
        host.isShown = true
        window.makeKeyAndOrderFront(null)
        app.activateIgnoringOtherApps(true)
    }

    /** The title bar takes on the colour of the content. */
    fun paint(background: Color, isDark: Boolean) = window.run {
        appearance = NSAppearance.appearanceNamed(
            if (isDark) NSAppearanceNameDarkAqua else NSAppearanceNameAqua
        )
        backgroundColor = background.run {
            NSColor.colorWithSRGBRed(
                red.toDouble(),
                green.toDouble(),
                blue.toDouble(),
                alpha.toDouble()
            )
        }
    }

    private inner class Events :
        NSObject(),
        NSWindowDelegateProtocol {
        override fun windowDidBecomeKey(notification: NSNotification) {
            host.isFocused = true
            onLook()
        }

        override fun windowDidResignKey(notification: NSNotification) {
            host.isFocused = false
            onLeave()
        }

        override fun windowWillClose(notification: NSNotification) {
            host.isShown = false
            NSApplication.sharedApplication.setActivationPolicy(
                NSApplicationActivationPolicy.NSApplicationActivationPolicyAccessory
            )
        }
    }
}
