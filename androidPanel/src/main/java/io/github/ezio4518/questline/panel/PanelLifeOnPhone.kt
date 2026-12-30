package io.github.ezio4518.questline.panel

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val FILE = "panel_life"
private const val RUNS_IN = "runs_in"
private const val RUNS_SINCE = "runs_since"
private const val ENDED_BY_USER = "ended_by_user"
private const val PAUSED = "paused"
private const val REFUSED = "refused"

/** How Android describes the end of an app that was swiped away from Recents. */
private const val SWIPED_AWAY = "remove task"

internal fun panelLife(context: Context) =
    PanelLife(PanelPreferences(context), PastOnPhone(context))

private class PanelPreferences(private val context: Context) : PanelMemory {
    private val file get() = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun read() = file.run {
        PanelMarks(
            runsIn = getString(RUNS_IN, null)?.let(Period::of),
            runsSince = getLong(RUNS_SINCE, 0),
            isEndedByUser = getBoolean(ENDED_BY_USER, false),
            isPaused = getBoolean(PAUSED, false),
            isRefused = getBoolean(REFUSED, false)
        )
    }

    override fun write(marks: PanelMarks, isUrgent: Boolean) = file.edit(commit = isUrgent) {
        putString(RUNS_IN, marks.runsIn?.toString())
        putLong(RUNS_SINCE, marks.runsSince)
        putBoolean(ENDED_BY_USER, marks.isEndedByUser)
        putBoolean(PAUSED, marks.isPaused)
        putBoolean(REFUSED, marks.isRefused)
    }
}

private class PastOnPhone(private val context: Context) : PhonePast {
    override val period: Period
        get() = Period(
            boots = Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.BOOT_COUNT,
                0
            ),
            installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        )

    override val upFor: Duration get() = SystemClock.elapsedRealtime().milliseconds

    override val time: Long get() = System.currentTimeMillis()

    override fun endingSince(time: Long): Ending? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 1)
            .firstOrNull { it.timestamp >= time }
            ?.ending
    }
}

@get:RequiresApi(Build.VERSION_CODES.R)
private val ApplicationExitInfo.ending: Ending
    get() = when (reason) {
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR -> Ending.CRASH

        // Some brands also end the panel then, which nobody expects who only tidies up.
        ApplicationExitInfo.REASON_USER_REQUESTED ->
            if (description == SWIPED_AWAY) Ending.PHONE else Ending.USER

        else -> Ending.PHONE
    }
