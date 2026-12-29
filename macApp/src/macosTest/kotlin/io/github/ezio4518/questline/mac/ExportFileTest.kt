@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.feature.settings.ExportFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfURL

class ExportFileTest {
    private val logger = RecordingLogger()
    private val folder = NSTemporaryDirectory()

    private fun place(path: String) = NSURL.fileURLWithPath("$folder/$path")

    @Test
    fun theTextGoesToThePlaceThatTheUserChose() = runTest {
        val place = place("export-${Uuid.random()}.json")
        assertTrue(ExportFile(logger) { "[\"Süß\"]" }.write(ExportFormat.JSON, place))
        assertEquals(
            "[\"Süß\"]",
            NSString.stringWithContentsOfURL(place, NSUTF8StringEncoding, null)
        )
    }

    @Test
    fun aPlaceThatCannotBeWrittenLogsWhatMacosSaid() = runTest {
        val place = place("${Uuid.random()}/export.json")
        assertFalse(ExportFile(logger) { "[]" }.write(ExportFormat.JSON, place))
        assertTrue("CODE=" in logger.entries.single().text)
    }

    @Test
    fun tasksThatCannotBeReadAreAFailureToo() = runTest {
        val file = ExportFile(logger) { error("no database") }
        assertFalse(file.write(ExportFormat.JSON, place("never.json")))
        assertIs<IllegalStateException>(logger.entries.single().cause)
    }
}
