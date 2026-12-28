@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.mac.hotkey.registerControlOption
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction

private const val Q_KEY = 12u

// A C function can't hold on to anything, so what it calls has to be here.
private var onPress: () -> Unit = {}

/**
 * Calls [action] for ⌃⌥Q in any app.
 *
 * @return false when another app has these keys already.
 */
fun registerHotKey(action: () -> Unit): Boolean {
    onPress = action
    return registerControlOption(Q_KEY, staticCFunction(::pressed)) == 0
}

// With a number that nobody needs, because Kotlin can't tell which function is meant without one.
@Suppress("UnusedParameter")
private fun pressed(unused: Int) = onPress()
