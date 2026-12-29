@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.mac.hotkey.onHotKey
import io.github.ezio4518.questline.mac.hotkey.registerControlOption
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction

private const val Q_KEY = 12u
private const val V_KEY = 9u

private const val NO_ERROR = 0

private enum class HotKeyEvent { HOT_KEY_NOT_REGISTERED }

private enum class HotKeyField { KEY, STATUS }

/** Keys that work in any app, together with Control and Option. */
enum class HotKey(internal val code: UInt) {
    /** ⌃⌥Q */
    OPEN(Q_KEY),

    /** ⌃⌥V */
    ADD_COPIED(V_KEY)
}

// A C function can't hold on to anything, so what it calls has to be here.
private var onPress: (HotKey) -> Unit = {}

/** Calls [action] for each [HotKey]. macOS doesn't say when another app has the same keys. */
internal fun registerHotKeys(logger: Logger, action: (HotKey) -> Unit) {
    onPress = action
    onHotKey(staticCFunction(::pressed))
    for (key in HotKey.entries) {
        val status = registerControlOption(key.code, key.ordinal.toUInt())
        if (status != NO_ERROR) {
            logger.warn(HotKeyEvent.HOT_KEY_NOT_REGISTERED) {
                put(HotKeyField.KEY, key)
                put(HotKeyField.STATUS, status)
            }
        }
    }
}

private fun pressed(id: Int) {
    HotKey.entries.getOrNull(id)?.let(onPress)
}
