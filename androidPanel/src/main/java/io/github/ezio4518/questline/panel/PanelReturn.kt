package io.github.ezio4518.questline.panel

import android.content.Context
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.PanelProblem
import io.github.ezio4518.questline.core.notices.NoticeEngine
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Port for the panel itself. */
internal interface PanelSwitch {
    val isRunning: Boolean

    /** Whether the user lets the panel lie above other apps. */
    val isAllowed: Boolean

    /** Android can refuse with an [IllegalStateException]. */
    fun start()
}

/**
 * Brings the panel back while nobody has the app open.
 *
 * @param onRefused Android didn't let it start.
 */
internal class PanelReturn(
    private val settings: SettingsRepository,
    private val stops: RemoteStops,
    private val life: PanelLife,
    private val panel: PanelSwitch,
    private val onRefused: suspend (Refusal) -> Unit
) {
    suspend fun isOn(): Boolean = settings.settings.first().panel.isOn

    suspend fun bringBack() {
        when {
            panel.isRunning || !isOn() -> Unit
            stops.isStopped(Stoppable.PANEL) -> life.pause()
            !panel.isAllowed || life.waitsForUser() -> Unit
            else -> start()
        }
    }

    // Android 12 to 14 let an app start this that may draw over others. From 15 on it also has to
    // have such a window on the screen already, or the battery exception.
    private suspend fun start() = try {
        panel.start()
    } catch (_: IllegalStateException) {
        // The next start of the app brings the panel back, so the user is asked for one.
        onRefused(life.refuse())
    }
}

internal fun KoinComponent.panelReturn(context: Context): PanelReturn {
    val analytics: AnalyticsTracker = get()
    val notices: NoticeEngine = get()
    val care: PanelCare = get()
    val panel = object : PanelSwitch {
        override val isRunning get() = PanelService.isRunning
        override val isAllowed get() = context.canShowPanel()

        override fun start() {
            PanelService.start(context)
        }
    }
    return PanelReturn(get(), get(), panelLife(context), panel) { refusal ->
        if (refusal.isNew && !refusal.wasPaused) {
            analytics.panelHasProblem(PanelProblem.START_REFUSED, care.health.value.brand)
        }
        notices.panelStopped(isOverAgain = refusal.wasPaused)
    }
}
