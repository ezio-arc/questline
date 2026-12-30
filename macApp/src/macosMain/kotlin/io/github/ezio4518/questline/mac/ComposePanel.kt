@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AppKit.NSBackingStoreBuffered
import platform.AppKit.NSColor
import platform.AppKit.NSEvent
import platform.AppKit.NSMainMenuWindowLevel
import platform.AppKit.NSPanel
import platform.AppKit.NSWindowCollectionBehaviorCanJoinAllSpaces
import platform.AppKit.NSWindowCollectionBehaviorFullScreenAuxiliary
import platform.AppKit.NSWindowCollectionBehaviorIgnoresCycle
import platform.AppKit.NSWindowCollectionBehaviorStationary
import platform.AppKit.NSWindowStyleMaskBorderless
import platform.AppKit.NSWindowStyleMaskNonactivatingPanel
import platform.Foundation.NSMakeRect
import platform.Foundation.NSSize

/** Above the menu bar, and above what macOS itself puts there. */
private const val ABOVE_THE_MENU_BAR = 3

/**
 * A clear window with Compose in it, above everything else and in every space. Clicks in it leave
 * the other app in front.
 *
 * @param onKey the same as in [ComposeHost].
 */
class ComposePanel(
    size: CValue<NSSize>,
    onKey: (NSEvent) -> Boolean,
    content: @Composable () -> Unit
) {
    val window: NSPanel = object : NSPanel(
        contentRect = size.useContents { NSMakeRect(0.0, 0.0, width, height) },
        styleMask = NSWindowStyleMaskBorderless or NSWindowStyleMaskNonactivatingPanel,
        backing = NSBackingStoreBuffered,
        defer = false
    ) {
        // A window without a title bar gets no keys otherwise. macOS offers them at the start of the
        // app too, and then what the user types for another app would be lost.
        override fun canBecomeKeyWindow() = isInUse

        override fun becomeKeyWindow() {
            super.becomeKeyWindow()
            host.isFocused = true
        }

        override fun resignKeyWindow() {
            super.resignKeyWindow()
            host.isFocused = false
        }
    }
    private val host = ComposeHost(window, takesFirstClick = true, onKey, content)

    /** Whether clicks and keys are for this window. They go to what is below it otherwise. */
    var isInUse = false
        set(value) {
            field = value
            window.ignoresMouseEvents = !value
        }

    init {
        window.apply {
            opaque = false
            backgroundColor = NSColor.clearColor
            hasShadow = false
            movable = false
            hidesOnDeactivate = false
            // Hiding the app is meant for its window. The next look at the notch would bring that back.
            canHide = false
            ignoresMouseEvents = true
            releasedWhenClosed = false
            level = NSMainMenuWindowLevel + ABOVE_THE_MENU_BAR
            collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces or
                NSWindowCollectionBehaviorStationary or
                NSWindowCollectionBehaviorFullScreenAuxiliary or
                NSWindowCollectionBehaviorIgnoresCycle
        }
        host.isShown = true
    }
}
