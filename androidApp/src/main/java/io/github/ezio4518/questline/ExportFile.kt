package io.github.ezio4518.questline

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import java.io.FileNotFoundException
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException

private enum class ExportEvent { EXPORT_FAILED, EXPORT_NOT_REMOVED }

/** A file that the user chose. It is there already, either empty or with something older in it. */
internal interface ExportFile {
    fun isEmpty(): Boolean

    /** Without the old content. */
    fun open(): OutputStream

    fun delete()
}

internal class FileOfUser(private val resolver: ContentResolver, private val place: Uri) :
    ExportFile {
    override fun isEmpty(): Boolean =
        resolver.query(place, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            it.moveToFirst() && !it.isNull(0) && it.getLong(0) == 0L
        } ?: false

    override fun open(): OutputStream = resolver.openOutputStream(place, "wt")
        ?: throw FileNotFoundException("The storage app gave no file")

    override fun delete() {
        DocumentsContract.deleteDocument(resolver, place)
    }
}

/**
 * Writes [text], which is made first, so an old file stays when that fails. A half written file goes
 * away, because it would look like a good one. Any app can be behind the file, and each fails in a
 * way of its own.
 *
 * @return false when it didn't work.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun ExportFile.save(logger: Logger, text: suspend () -> String): Boolean {
    var isOpened = false
    return try {
        val content = text().toByteArray()
        open().use {
            isOpened = true
            it.write(content)
        }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(ExportEvent.EXPORT_FAILED, e)
        remove(logger, isBroken = isOpened)
        false
    }
}

@Suppress("TooGenericExceptionCaught")
private fun ExportFile.remove(logger: Logger, isBroken: Boolean) = try {
    if (isBroken || isEmpty()) delete() else Unit
} catch (e: Exception) {
    logger.error(ExportEvent.EXPORT_NOT_REMOVED, e)
}
