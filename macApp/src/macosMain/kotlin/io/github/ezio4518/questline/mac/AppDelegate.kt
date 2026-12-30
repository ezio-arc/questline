@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationDelegateProtocol
import platform.CoreServices.kAEOpenApplication
import platform.CoreServices.keyAELaunchedAsLogInItem
import platform.CoreServices.keyAEPropData
import platform.Foundation.NSAppleEventManager
import platform.Foundation.NSNotification
import platform.Foundation.NSProcessInfo
import platform.darwin.NSObject

/**
 * @param onStart hears whether the user opened the app, and not macOS after the login or an update.
 * @param onOpen the user opened the app while it was running.
 */
class AppDelegate(private val onStart: (byUser: Boolean) -> Unit, private val onOpen: () -> Unit) :
    NSObject(),
    NSApplicationDelegateProtocol {
    override fun applicationDidFinishLaunching(notification: NSNotification) {
        val event = NSAppleEventManager.sharedAppleEventManager().currentAppleEvent
        val isAfterLogin = event?.eventID == kAEOpenApplication &&
            event.paramDescriptorForKeyword(keyAEPropData)?.enumCodeValue ==
            keyAELaunchedAsLogInItem
        val isAfterUpdate = AFTER_UPDATE in NSProcessInfo.processInfo.arguments
        onStart(!isAfterLogin && !isAfterUpdate)
    }

    override fun applicationShouldHandleReopen(
        sender: NSApplication,
        hasVisibleWindows: Boolean
    ): Boolean {
        onOpen()
        return false
    }
}
