package io.github.ezio4518.questline.panel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Brings the panel back after a restart of the phone and after an update of the app. */
class PanelStarter :
    BroadcastReceiver(),
    KoinComponent {
    private val settings: SettingsRepository by inject()
    private val scope: CoroutineScope by inject()
    private val stops: RemoteStops by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                val isWanted = settings.settings.first().panel.isOn &&
                    !stops.isStopped(Stoppable.PANEL)
                if (isWanted && context.canShowPanel()) PanelService.start(context)
            } finally {
                pending.finish()
            }
        }
    }
}
