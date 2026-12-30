package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.rules.TitleModel
import io.github.ezio4518.questline.core.rules.TitleWriter
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSPipe
import platform.Foundation.NSString
import platform.Foundation.NSTask
import platform.Foundation.NSTaskTerminationReasonExit
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.readDataToEndOfFile
import platform.Foundation.waitUntilExit
import platform.Foundation.writeData

private enum class TitleEvent { NO_TITLE }

private enum class TitleField { REASON }

/**
 * Up to [UNKNOWN] in the order of `NoTitle` in `Title.swift`, whose numbers start at [FIRST_CODE].
 * The program can't say the others about itself.
 */
internal enum class NoTitle {
    BUILT_WITHOUT_MODEL,
    OLD_SYSTEM,
    NOT_THIS_MAC,
    TURNED_OFF,
    NOT_READY,
    LANGUAGE,
    REFUSED,
    TOO_LONG,
    UNKNOWN,
    NOT_STARTED,
    STOPPED
}

private const val FIRST_CODE = 10

/** @property reason null when there is a [title]. */
internal class Answer(val title: String?, val reason: NoTitle? = null)

/** Asks the program from `Title.swift`. macOS brings its model by itself. */
class TitlesOnMac(private val logger: Logger) : TitleWriter {
    override suspend fun titleFor(message: String): String? {
        val program = NSBundle.mainBundle.pathForAuxiliaryExecutable("title") ?: return null
        val answer = ask(program, message)
        answer.reason?.let { logger.warn(TitleEvent.NO_TITLE) { put(TitleField.REASON, it) } }
        return answer.title
    }

    override suspend fun model() = TitleModel.NONE

    override suspend fun download(onProgress: (Int) -> Unit) = false

    override suspend fun refuse() = Unit
}

/** Ends the [program] when nobody waits for the answer any more. */
@OptIn(ExperimentalForeignApi::class)
internal suspend fun ask(program: String, message: String): Answer = withContext(Dispatchers.IO) {
    val answer = NSPipe()
    val task = NSTask().apply {
        executableURL = NSURL.fileURLWithPath(program)
        standardInput = pipeWith(message)
        standardOutput = answer
    }
    // launch() would end the app when the program can't start.
    if (!task.launchAndReturnError(null)) return@withContext Answer(null, NoTitle.NOT_STARTED)
    val ending = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            task.terminate()
        }
    }
    val data = answer.fileHandleForReading.readDataToEndOfFile()
    task.waitUntilExit()
    ending.cancel()
    val title = NSString.create(data, NSUTF8StringEncoding)?.toString()?.ifBlank { null }
    Answer(title, task.reason().takeIf { title == null })
}

/** Written before the start, while the pipe surely has a reader. Without one, macOS ends the app. */
@Suppress("CAST_NEVER_SUCCEEDS")
private fun pipeWith(message: String) = NSPipe().apply {
    fileHandleForWriting.run {
        (message as NSString).dataUsingEncoding(NSUTF8StringEncoding)?.let { writeData(it) }
        closeFile()
    }
}

private fun NSTask.reason(): NoTitle = when {
    terminationReason != NSTaskTerminationReasonExit -> NoTitle.STOPPED
    else -> NoTitle.entries.getOrNull(terminationStatus - FIRST_CODE) ?: NoTitle.UNKNOWN
}
