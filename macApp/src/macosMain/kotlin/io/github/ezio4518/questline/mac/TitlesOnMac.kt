package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.rules.MAX_READ_BY_MODEL
import io.github.ezio4518.questline.core.rules.TitleWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSPipe
import platform.Foundation.NSString
import platform.Foundation.NSTask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.launch
import platform.Foundation.launchPath
import platform.Foundation.readDataToEndOfFile
import platform.Foundation.writeData

/** Asks the program from `Title.swift`. macOS brings its model by itself. */
object TitlesOnMac : TitleWriter {
    override suspend fun titleFor(message: String): String? {
        val program = NSBundle.mainBundle.pathForAuxiliaryExecutable("title") ?: return null
        return withContext(Dispatchers.IO) {
            ask(program, message.take(MAX_READ_BY_MODEL)).ifBlank { null }
        }
    }

    override suspend fun needsDownload() = false

    override suspend fun download() = false
}

@Suppress("CAST_NEVER_SUCCEEDS")
internal fun ask(program: String, message: String): String {
    val question = NSPipe()
    val answer = NSPipe()
    // Before the start, while the pipe surely has a reader. Without one, macOS ends the app.
    question.fileHandleForWriting.run {
        (message as NSString).dataUsingEncoding(NSUTF8StringEncoding)?.let { writeData(it) }
        closeFile()
    }
    NSTask().apply {
        launchPath = program
        standardInput = question
        standardOutput = answer
        launch()
    }
    val data = answer.fileHandleForReading.readDataToEndOfFile()
    return NSString.create(data, NSUTF8StringEncoding)?.toString().orEmpty()
}
