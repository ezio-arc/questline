package io.github.ezio4518.questline.system

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val SOON = "sync-soon"
private const val REGULAR = "sync-regular"

private const val MAX_TRIES = 5

private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/** Only the user can help with the other problems. */
internal fun SyncOutcome?.isWorthARetry(triesBefore: Int): Boolean {
    val problem = (this as? SyncOutcome.Failed)?.problem
    val canPass = problem == SyncProblem.OFFLINE || problem == SyncProblem.OTHER
    return canPass && triesBefore < MAX_TRIES
}

/** Sends what the user changed, as soon as the phone is online, also after the app was closed. */
class SoonSync(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val backup: Backup by inject()

    override suspend fun doWork(): Result =
        if (backup.sync().isWorthARetry(runAttemptCount)) Result.retry() else Result.success()

    companion object {
        /** @param isNew something changed since the app started. */
        fun schedule(context: Context, isNew: Boolean) {
            val sync = OneTimeWorkRequestBuilder<SoonSync>().setConstraints(online).build()
            // A new change replaces the one that waits offline, and gets all its tries. What is left
            // from before must not start them again with each start of the app.
            val policy = if (isNew) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(SOON, policy, sync)
        }
    }
}

/**
 * Brings what other phones and other services changed, so that the reminders fit even when nobody
 * opens the app.
 */
class RegularSync(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val backup: Backup by inject()
    private val connections: Connections by inject()

    override suspend fun doWork(): Result {
        // First, so that what it finds goes along.
        connections.refresh()
        backup.sync()
        return Result.success()
    }

    companion object {
        /** Runs as long as the app does. */
        suspend fun follow(context: Context, backup: Backup, connections: Connections) = combine(
            backup.isOn,
            connections.isOn
        ) { hasBackup, hasConnection ->
            hasBackup || hasConnection
        }.distinctUntilChanged().collect { isOn ->
            val work = WorkManager.getInstance(context)
            if (isOn) {
                val sync = PeriodicWorkRequestBuilder<RegularSync>(
                    PeriodicWorkRequest.MIN_PERIODIC_INTERVAL_MILLIS,
                    TimeUnit.MILLISECONDS
                ).setConstraints(online).build()
                // Not KEEP, or a phone would stay with the interval of the app that it had before.
                work.enqueueUniquePeriodicWork(REGULAR, ExistingPeriodicWorkPolicy.UPDATE, sync)
            } else {
                work.cancelUniqueWork(SOON)
                work.cancelUniqueWork(REGULAR)
            }
        }
    }
}
