package io.github.ezio4518.questline.logging

import android.util.Log
import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.LogLevel
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.inPieces

private const val TAG = "Questline"

/** Logcat cuts an entry off at about 4,000 bytes. */
private const val LONGEST_ENTRY = 3_000

/**
 * Only this and [LogcatAnalytics] may use Android's own Log. Detekt refuses it anywhere else.
 *
 * @param showsDebug false in the app that users get.
 */
class LogcatLogger(private val showsDebug: Boolean) : Logger {
    override fun log(entry: LogEntry) {
        if (entry.level == LogLevel.DEBUG && !showsDebug) return
        val stack = entry.cause?.stackWithoutMessages()
        listOfNotNull(entry.text, stack).joinToString("\n").inPieces(LONGEST_ENTRY)
            .forEach { Log.println(entry.level.priority, TAG, it) }
    }
}

internal val LogLevel.priority: Int
    get() = when (this) {
        LogLevel.DEBUG -> Log.DEBUG
        LogLevel.INFO -> Log.INFO
        LogLevel.WARN -> Log.WARN
        LogLevel.ERROR -> Log.ERROR
    }
