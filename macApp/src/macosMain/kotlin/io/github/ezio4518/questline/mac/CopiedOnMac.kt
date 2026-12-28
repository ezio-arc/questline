package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.feature.components.Copied
import io.github.ezio4518.questline.feature.components.CopiedText
import platform.AppKit.NSPasteboard
import platform.AppKit.NSPasteboardTypeString
import platform.AppKit.NSWorkspace

/** Slack and Teams. */
private val WORK_APPS =
    setOf("com.tinyspeck.slackmacgap", "com.microsoft.teams2", "com.microsoft.teams")

/** The panel at the notch leaves the other app in front, so that one is where the text is from. */
object CopiedOnMac : Copied {
    override fun isThere() = NSPasteboard.generalPasteboard.types.orEmpty()
        .contains(NSPasteboardTypeString)

    override fun read(): CopiedText? =
        NSPasteboard.generalPasteboard.stringForType(NSPasteboardTypeString)?.let {
            val app = NSWorkspace.sharedWorkspace.frontmostApplication?.bundleIdentifier
            CopiedText(it, isFromWork = app in WORK_APPS)
        }
}
