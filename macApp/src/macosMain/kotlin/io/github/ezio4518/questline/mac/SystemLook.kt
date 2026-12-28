package io.github.ezio4518.questline.mac

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import platform.Foundation.NSDistributedNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults

/** Whether the Mac is in dark mode. Compose reads that only once, at the start. */
class SystemLook {
    var isDark by mutableStateOf(read())
        private set

    init {
        NSDistributedNotificationCenter.defaultCenter().addObserverForName(
            name = "AppleInterfaceThemeChangedNotification",
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { isDark = read() }
    }

    private fun read() =
        NSUserDefaults.standardUserDefaults.stringForKey("AppleInterfaceStyle") == "Dark"
}
