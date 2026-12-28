package io.github.ezio4518.questline.logging

import android.app.Activity
import com.microsoft.clarity.Clarity
import com.microsoft.clarity.ClarityConfig
import curtains.Curtains
import curtains.OnRootViewAddedListener
import io.github.ezio4518.questline.CLARITY_PROJECT
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.isDebuggable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Records with Clarity how the user moves through the screens, for as long as they agree to share
 * the usage. Every text and picture is hidden before a recording is stored or sent.
 */
class ScreenRecording(private val settings: SettingsRepository, private val stops: RemoteStops) {
    private var isStarted = false

    /** Runs until it is cancelled, on the main thread. [activity] has to be on the screen. */
    suspend fun follow(activity: Activity) {
        if (activity.isDebuggable) return
        combine(settings.settings, stops.stopped) { settings, stopped ->
            settings.shareUsage && Stoppable.RECORDING !in stopped
        }.distinctUntilChanged().collect { isWanted ->
            when {
                isStarted -> if (isWanted) Clarity.resume() else Clarity.pause()
                isWanted -> start(activity)
            }
        }
    }

    private fun start(activity: Activity) {
        if (!hideEveryWindow(activity)) return
        isStarted = Clarity.initialize(activity, ClarityConfig(CLARITY_PROJECT))
        Clarity.consent(false, true)
    }

    /**
     * A dialog, a sheet and a menu are windows of their own, so hiding the one of the activity isn't
     * enough. False when Android doesn't tell about new windows, and then nothing may be recorded.
     */
    private fun hideEveryWindow(activity: Activity): Boolean {
        val open = Curtains.rootViews
        Curtains.onRootViewsChangedListeners += OnRootViewAddedListener(Clarity::maskView)
        open.forEach(Clarity::maskView)
        return activity.window.decorView in open
    }
}
