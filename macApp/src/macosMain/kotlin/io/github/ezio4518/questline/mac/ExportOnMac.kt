@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.words.ExportTexts
import io.github.ezio4518.questline.feature.settings.ExportFormat
import io.github.ezio4518.questline.feature.settings.ExportSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AppKit.NSAlert
import platform.AppKit.NSModalResponseOK
import platform.AppKit.NSSavePanel
import platform.AppKit.NSWindow
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToURL

private enum class ExportEvent { EXPORT_FAILED }

/** Asks where the file goes and writes it. */
class ExportOnMac(
    private val source: ExportSource,
    private val quests: Quests,
    private val logger: Logger,
    private val scope: CoroutineScope
) {
    fun export(format: ExportFormat, window: NSWindow) {
        scope.launch {
            val question = NSSavePanel.savePanel()
            question.nameFieldStringValue =
                "${ExportTexts.fileName(quests.today())}.${format.name.lowercase()}"
            question.beginSheetModalForWindow(window) { answer ->
                val place = question.URL.takeIf { answer == NSModalResponseOK }
                if (place != null) scope.launch { write(format, place, window) }
            }
        }
    }

    private suspend fun write(format: ExportFormat, place: NSURL, window: NSWindow) {
        val isSaved = withContext(Dispatchers.Default) {
            NSString.create(string = source.text(format))
                .writeToURL(place, atomically = true, NSUTF8StringEncoding, error = null)
        }
        if (isSaved) return
        logger.error(ExportEvent.EXPORT_FAILED)
        NSAlert().apply { messageText = ExportTexts.NOT_SAVED }
            .beginSheetModalForWindow(window, completionHandler = null)
    }
}
