package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.notices.AppInFront
import kotlin.concurrent.Volatile

/** Whether the user works in the window. The notch shows no rituals, so it doesn't count. */
internal class WindowInFront : AppInFront {
    @Volatile
    private var isInFront = false

    override fun isSeen(): Boolean = isInFront

    fun came() {
        isInFront = true
    }

    fun left() {
        isInFront = false
    }
}
