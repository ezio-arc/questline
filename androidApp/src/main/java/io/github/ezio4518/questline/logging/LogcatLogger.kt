package io.github.ezio4518.questline.logging

import android.util.Log
import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.LogLevel
import io.github.ezio4518.questline.core.logging.Logger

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

/** Cut at the ends of lines. Only a line that is longer than [longest] itself is cut inside. */
internal fun String.inPieces(longest: Int): List<String> = lines()
    .flatMap { it.chunked(longest).ifEmpty { listOf("") } }
    .fold(emptyList()) { pieces, line ->
        val longer = pieces.lastOrNull()?.let { "$it\n$line" }
        if (longer != null && longer.length <= longest) {
            pieces.dropLast(1) + longer
        } else {
            pieces + line
        }
    }
