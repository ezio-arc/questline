package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.LogLevel
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.inPieces
import io.github.ezio4518.questline.mac.systemlog.writeToSystemLog
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.darwin.OS_LOG_TYPE_DEBUG
import platform.darwin.OS_LOG_TYPE_DEFAULT
import platform.darwin.OS_LOG_TYPE_ERROR
import platform.darwin.OS_LOG_TYPE_INFO

/** macOS cuts a text off at 1,024 bytes. */
private const val LONGEST_ENTRY = 1_000

/** Also ends an exception that names itself as its cause. */
private const val MAX_EXCEPTIONS = 20

/** For the Console app, and for the Terminal when the app was started there. */
class LoggerOnMac : Logger {
    @OptIn(ExperimentalForeignApi::class)
    override fun log(entry: LogEntry) {
        val stack = entry.cause?.stackWithoutMessages()
        val text = listOfNotNull("${entry.level} ${entry.text}", stack).joinToString("\n")
        println(text)
        text.inPieces(LONGEST_ENTRY).forEach { writeToSystemLog(entry.level.type, it) }
    }
}

private val LogLevel.type: UByte
    get() = when (this) {
        LogLevel.DEBUG -> OS_LOG_TYPE_DEBUG
        LogLevel.INFO -> OS_LOG_TYPE_INFO
        LogLevel.WARN -> OS_LOG_TYPE_DEFAULT
        LogLevel.ERROR -> OS_LOG_TYPE_ERROR
    }

/** What went wrong and where, without the messages, because those can repeat a task title. */
@OptIn(ExperimentalNativeApi::class)
internal fun Throwable.stackWithoutMessages(): String =
    generateSequence(this) { it.cause }.take(MAX_EXCEPTIONS).joinToString("\nCaused by: ") {
        val type = it::class.qualifiedName ?: "Throwable"
        (listOf(type) + it.getStackTrace()).joinToString("\n    at ")
    }
