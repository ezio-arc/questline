package io.github.ezio4518.questline.logging

import android.app.Activity
import com.microsoft.clarity.Clarity
import com.microsoft.clarity.ClarityConfig
import io.github.ezio4518.questline.CLARITY_PROJECT
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.isPublished
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

private const val ALLOWS_ADS = false
private const val ALLOWS_ANALYTICS = true

internal fun recordingSwitch(settings: SettingsRepository, stops: RemoteStops): Flow<Boolean> =
    combine(settings.settings, stops.stopped) { now, stopped ->
        now.mayRecord && Stoppable.RECORDING !in stopped
    }.distinctUntilChanged()

/**
 * Records with Clarity how the user moves through the screens, for as long as they agree to that.
 * Every text and picture is hidden before a recording is stored or sent.
 */
class ScreenRecording(private val settings: SettingsRepository, private val stops: RemoteStops) {
    private val masks = WindowMasks(Clarity::maskView)
    private var isStarted = false

    /** Runs until it is cancelled, on the main thread. [activity] has to be on the screen. */
    suspend fun follow(activity: Activity) {
        if (!activity.isPublished) return
        recordingSwitch(settings, stops).collect { isWanted ->
            if (isWanted) {
                record(activity)
            } else if (isStarted) {
                Clarity.pause()
            }
        }
    }

    private fun record(activity: Activity) {
        if (!masks.coverAll(activity.window.decorView)) return
        // Clarity's own handler reads the message of a crash. It is there once a session starts.
        Clarity.setOnSessionStartedCallback { CrashesWithoutText.putOnTop() }
        // Also when it was started before. Without a network Clarity gives up and doesn't say so,
        // and while it runs, it ignores the call.
        isStarted = Clarity.initialize(activity, ClarityConfig(CLARITY_PROJECT))
        Clarity.consent(ALLOWS_ADS, ALLOWS_ANALYTICS)
        if (Clarity.isPaused()) Clarity.resume()
    }
}
