@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.mac.hotkey.onHotKey
import io.github.ezio4518.questline.mac.hotkey.registerControlOption
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction

private const val Q_KEY = 12u
private const val V_KEY = 9u

/** Keys that work in any app, together with Control and Option. */
enum class HotKey(internal val code: UInt) {
    /** ⌃⌥Q */
    OPEN(Q_KEY),

    /** ⌃⌥V */
    ADD_COPIED(V_KEY)
}

// A C function can't hold on to anything, so what it calls has to be here.
private var onPress: (HotKey) -> Unit = {}

/** Calls [action] for each [HotKey] that no other app has already. */
fun registerHotKeys(action: (HotKey) -> Unit) {
    onPress = action
    onHotKey(staticCFunction(::pressed))
    HotKey.entries.forEach { registerControlOption(it.code, it.ordinal.toUInt()) }
}

private fun pressed(id: Int) {
    HotKey.entries.getOrNull(id)?.let(onPress)
}
