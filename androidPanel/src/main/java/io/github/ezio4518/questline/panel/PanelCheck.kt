package io.github.ezio4518.questline.panel

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.ezio4518.questline.core.data.RemoteStops
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val NAME = "panel-check"

/** Looks from time to time whether the panel is still there, and starts it again if it is not. */
class PanelCheck(private val context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val stops: RemoteStops by inject()

    override suspend fun doWork(): Result {
        val panel = panelReturn(context)
        if (panel.isOn()) {
            stops.refresh()
            panel.bringBack()
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val check = PeriodicWorkRequestBuilder<PanelCheck>(
                PeriodicWorkRequest.MIN_PERIODIC_INTERVAL_MILLIS,
                TimeUnit.MILLISECONDS
            ).build()
            // Not KEEP, or a phone would stay with the interval of the app that it had before.
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, check)
        }
    }
}
