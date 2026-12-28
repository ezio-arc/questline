package io.github.ezio4518.questline.mac

import platform.AppKit.NSWorkspace
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL

/** Opens the app that [address] belongs to, from any thread. */
internal fun openOnMac(address: String) = NSOperationQueue.mainQueue.addOperationWithBlock {
    NSURL.URLWithString(address)?.let { NSWorkspace.sharedWorkspace.openURL(it) }
}
