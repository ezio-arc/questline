package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.feature.components.Copied
import io.github.ezio4518.questline.feature.components.CopiedText
import platform.AppKit.NSPasteboard
import platform.AppKit.NSPasteboardTypeString
import platform.AppKit.NSWorkspace

/** Slack and Teams. */
private val WORK_APPS =
    setOf("com.tinyspeck.slackmacgap", "com.microsoft.teams2", "com.microsoft.teams")

/**
 * macOS doesn't say which app a text was copied in, so the one in front stands in for it. That is
 * wrong after a change of the app, and in our own window no text is ever from work.
 */
object CopiedOnMac : Copied {
    override fun isThere() = NSPasteboard.generalPasteboard.types.orEmpty()
        .contains(NSPasteboardTypeString)

    override fun read(): CopiedText? =
        NSPasteboard.generalPasteboard.stringForType(NSPasteboardTypeString)?.let {
            val app = NSWorkspace.sharedWorkspace.frontmostApplication?.bundleIdentifier
            CopiedText(it, isFromWork = app in WORK_APPS)
        }
}
