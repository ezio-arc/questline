package io.github.ezio4518.questline.core.model

/**
 * How the panel at the notch of a Mac behaves.
 *
 * @property showsDay whether the ring and the next meeting are beside the closed notch.
 * @property opensInFullScreen whether the pointer opens it above an app in full screen too.
 */
data class NotchSettings(val showsDay: Boolean = true, val opensInFullScreen: Boolean = false)
