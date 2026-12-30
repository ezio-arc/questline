package io.github.ezio4518.questline.logging

import android.view.View
import curtains.Curtains
import curtains.OnRootViewAddedListener

/**
 * Hides every window of the app from a recording. A dialog, a sheet and a menu are windows of their
 * own, so to hide the one of the activity isn't enough. Only for the main thread.
 */
internal class WindowMasks(private val mask: (View) -> Unit) {
    private var isListening = false

    /**
     * From now on also each new window.
     *
     * @param shown a window that is open.
     * @return false when Android doesn't tell about the windows. Then nothing may be recorded.
     */
    fun coverAll(shown: View): Boolean {
        val open = Curtains.rootViews
        if (shown !in open) return false
        if (!isListening) {
            Curtains.onRootViewsChangedListeners += OnRootViewAddedListener(mask)
            isListening = true
        }
        open.forEach(mask)
        return true
    }
}
