@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.words.MacTexts
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.AppKit.NSMenu
import platform.AppKit.NSMenuItem
import platform.Foundation.NSSelectorFromString
import platform.darwin.NSObject

/** The menus at the top of the screen while the window is in front. They make its shortcuts work. */
class MainMenu(private val onAdd: () -> Unit, private val onSettingsOpen: () -> Unit) : NSObject() {
    val menu = NSMenu().apply {
        // macOS puts the name of the app on the first one.
        addMenu("") {
            addItem(own(MacTexts.SETTINGS, "settings", ","))
            addItem(NSMenuItem.separatorItem())
            addItem(NSMenuItem(MacTexts.HIDE, NSSelectorFromString("hide:"), "h"))
            addItem(NSMenuItem(MacTexts.QUIT, NSSelectorFromString("terminate:"), "q"))
        }
        addMenu(MacTexts.TASKS) { addItem(own(MacTexts.ADD, "add", "n")) }
        addMenu(MacTexts.WINDOW) {
            addItem(NSMenuItem(MacTexts.CLOSE, NSSelectorFromString("performClose:"), "w"))
            addItem(NSMenuItem(MacTexts.MINIMIZE, NSSelectorFromString("performMiniaturize:"), "m"))
        }
    }

    private fun own(title: String, action: String, key: String) =
        NSMenuItem(title, NSSelectorFromString(action), key).also { it.target = this }

    @ObjCAction
    fun add() = onAdd()

    @ObjCAction
    fun settings() = onSettingsOpen()
}

private fun NSMenu.addMenu(name: String, fill: NSMenu.() -> Unit) =
    addItem(NSMenuItem().apply { submenu = NSMenu(name).apply(fill) })
