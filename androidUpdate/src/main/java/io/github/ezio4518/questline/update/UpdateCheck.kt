package io.github.ezio4518.questline.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val REGULAR = "update-check"
private const val SOON = "update-check-soon"
private const val EVERY_HOURS = 6L
private const val RETRY_MINUTES = 10L

/** After these, the next regular check has to do. */
private const val MAX_TRIES = 5

/** Who only looks something up in another app is back before this. */
private const val AFTER_LEAVING_MINUTES = 1L

/** Looks for a new version, and installs it when nobody uses the app. */
class UpdateCheck(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters),
    KoinComponent {
    private val updates: Updates by inject()

    override suspend fun doWork(): Result {
        val isDone = updates.download() && updates.installQuietly()
        return if (isDone || runAttemptCount >= MAX_TRIES) Result.success() else Result.retry()
    }

    /** Both read from disk, so not on the main thread. */
    companion object {
        private val online =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val check = PeriodicWorkRequestBuilder<UpdateCheck>(EVERY_HOURS, TimeUnit.HOURS)
                .setConstraints(online)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MINUTES, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(REGULAR, ExistingPeriodicWorkPolicy.KEEP, check)
        }

        /** For the moment the user leaves the app. Some phones hold the regular check back for days. */
        fun soon(context: Context) {
            val check = OneTimeWorkRequestBuilder<UpdateCheck>()
                .setConstraints(online)
                .setInitialDelay(AFTER_LEAVING_MINUTES, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MINUTES, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, check)
        }
    }
}
