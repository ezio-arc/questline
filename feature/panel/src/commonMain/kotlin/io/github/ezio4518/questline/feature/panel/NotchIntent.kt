package io.github.ezio4518.questline.feature.panel

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Long enough that a pointer on its way to a menu doesn't open the notch. */
private val OPEN_AFTER = 120.milliseconds

/** Long enough to come back after leaving by accident. */
private val CLOSE_AFTER = 350.milliseconds

/**
 * Where the pointer is.
 *
 * @property inNotch over what is seen of the closed notch.
 * @property inPanel over the open panel, or close to it.
 * @property isPressed something may be dragged, such as a window.
 */
data class Pointer(val inNotch: Boolean, val inPanel: Boolean, val isPressed: Boolean = false)

/**
 * What the pointer wants from the notch. The caller passes in every move of the pointer, and looks
 * again after [wait] when it stands still, and whenever the notch gets busy or stops being busy.
 */
sealed interface NotchIntent {
    /** Null while the clock can't change anything. */
    val wait: Duration?

    fun next(pointer: Pointer, now: Duration, isBusy: Boolean): NotchIntent

    /** @property isBlocked the pointer has to leave before the notch opens for it again. */
    data class Closed(val isBlocked: Boolean = false, val arrivedAt: Duration? = null) :
        NotchIntent {
        override val wait get() = arrivedAt?.let { OPEN_AFTER }

        override fun next(pointer: Pointer, now: Duration, isBusy: Boolean) = when {
            !pointer.inNotch -> Closed()
            // Somebody drags a window to the top of the screen.
            pointer.isPressed -> Closed(isBlocked = true)
            isBlocked -> this
            arrivedAt == null -> copy(arrivedAt = now)
            now - arrivedAt >= OPEN_AFTER -> Open(wasInside = true)
            else -> this
        }
    }

    /**
     * @property wasInside false after the keyboard opened it with the pointer somewhere else. Then
     * leaving can't close it.
     */
    data class Open(val wasInside: Boolean, val leftAt: Duration? = null) : NotchIntent {
        override val wait get() = leftAt?.let { CLOSE_AFTER }

        /** @param isBusy something typed or asked would be lost out of sight. */
        override fun next(pointer: Pointer, now: Duration, isBusy: Boolean) = when {
            pointer.inPanel -> Open(wasInside = true)
            !wasInside || isBusy || pointer.isPressed -> copy(leftAt = null)
            leftAt == null -> copy(leftAt = now)
            now - leftAt >= CLOSE_AFTER -> Closed()
            else -> this
        }
    }
}
