package io.github.ezio4518.questline

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.panel.canShowPanel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val LONGEST_WAIT = 3.seconds

/** False on a small phone since Android 10, where nobody can give the permission. */
internal fun Context.canGetPanel(): Boolean = canShowPanel() ||
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
    !getSystemService(ActivityManager::class.java).isLowRamDevice

/**
 * Whether the edge panel may run. It asks for a new stop first, because a panel that crashes at its
 * start would end the app before a later answer. Without a network it goes on with the last one.
 */
internal fun panelSwitch(settings: SettingsRepository, stops: RemoteStops): Flow<Boolean> =
    channelFlow {
        val question = launch { stops.refresh() }
        withTimeoutOrNull(LONGEST_WAIT) { question.join() }
        combine(settings.settings, stops.stopped) { now, stopped ->
            now.panel.isOn && Stoppable.PANEL !in stopped
        }.distinctUntilChanged().collect(::send)
    }
