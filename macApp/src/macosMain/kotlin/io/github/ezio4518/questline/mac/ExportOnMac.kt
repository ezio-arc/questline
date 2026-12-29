@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.words.ExportTexts
import io.github.ezio4518.questline.feature.settings.ExportFormat
import io.github.ezio4518.questline.feature.settings.ExportSource
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AppKit.NSAlert
import platform.AppKit.NSModalResponseOK
import platform.AppKit.NSSavePanel
import platform.AppKit.NSWindow
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToURL

private enum class ExportEvent { EXPORT_FAILED }

private enum class ExportField { CODE }

/** Writes what [text] says for a format. */
internal class ExportFile(
    private val logger: Logger,
    private val text: suspend (ExportFormat) -> String
) {
    // The database has no common exception type for all the ways in which reading can fail.
    @Suppress("TooGenericExceptionCaught")
    suspend fun write(format: ExportFormat, place: NSURL): Boolean =
        withContext(Dispatchers.Default) {
            try {
                write(text(format), place)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(ExportEvent.EXPORT_FAILED, e)
                false
            }
        }

    private fun write(text: String, place: NSURL): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val isSaved = NSString.create(string = text)
            .writeToURL(place, atomically = true, NSUTF8StringEncoding, error.ptr)
        if (!isSaved) {
            logger.error(ExportEvent.EXPORT_FAILED) {
                error.value?.let { put(ExportField.CODE, it.code) }
            }
        }
        isSaved
    }
}

/** Asks where the file goes and writes it. */
class ExportOnMac(
    source: ExportSource,
    private val quests: Quests,
    logger: Logger,
    private val scope: CoroutineScope
) {
    private val file = ExportFile(logger, source::text)

    fun export(format: ExportFormat, window: NSWindow) {
        scope.launch {
            val question = NSSavePanel.savePanel()
            question.nameFieldStringValue =
                "${ExportTexts.fileName(quests.today())}.${format.name.lowercase()}"
            question.beginSheetModalForWindow(window) { answer ->
                val place = question.URL.takeIf { answer == NSModalResponseOK }
                if (place != null) {
                    scope.launch { if (!file.write(format, place)) tellNotSaved(window) }
                }
            }
        }
    }

    private fun tellNotSaved(window: NSWindow) =
        NSAlert().apply { messageText = ExportTexts.NOT_SAVED }
            .beginSheetModalForWindow(window, completionHandler = null)
}
