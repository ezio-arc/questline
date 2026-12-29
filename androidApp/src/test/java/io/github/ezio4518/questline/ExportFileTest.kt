package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.testing.RecordingLogger
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExportFileTest {
    private val logger = RecordingLogger()

    /** @param content of the file, or null when it is gone. */
    private class FakeFile(var content: String?, val failsAt: Step? = null) : ExportFile {
        enum class Step { OPEN, WRITE, DELETE }

        override fun isEmpty() = content.isNullOrEmpty()

        override fun open(): OutputStream {
            if (failsAt == Step.OPEN) throw UnsupportedOperationException("wt")
            content = ""
            return object : ByteArrayOutputStream() {
                override fun write(bytes: ByteArray) {
                    if (failsAt == Step.WRITE) throw IOException("disk full")
                    super.write(bytes)
                }

                override fun close() {
                    content = toString()
                }
            }
        }

        override fun delete() {
            if (failsAt == Step.DELETE) throw SecurityException("no")
            content = null
        }
    }

    private val events get() = logger.entries.map { it.event }

    @Test
    fun theTextReplacesTheOldOne() = runTest {
        val file = FakeFile("last month")

        assertTrue(file.save(logger) { "tasks" })
        assertEquals("tasks", file.content)
    }

    @Test
    fun anOldFileStaysWhenTheTasksCanNotBeRead() = runTest {
        val file = FakeFile("last month")

        assertFalse(file.save(logger) { error("database") })
        assertEquals("last month", file.content)
        assertEquals(listOf("EXPORT_FAILED"), events)
    }

    @Test
    fun anOldFileStaysWhenItsAppCanNotReplaceIt() = runTest {
        val file = FakeFile("last month", FakeFile.Step.OPEN)

        assertFalse(file.save(logger) { "tasks" })
        assertEquals("last month", file.content)
    }

    @Test
    fun aNewFileWithoutTheTasksGoesAway() = runTest {
        for (file in listOf(FakeFile("", FakeFile.Step.OPEN), FakeFile("", FakeFile.Step.WRITE))) {
            assertFalse(file.save(logger) { "tasks" })
            assertEquals(null, file.content)
        }
    }

    @Test
    fun aFileThatCanNotBeRemovedIsOnlyLogged() = runTest {
        val file = FakeFile("", FakeFile.Step.DELETE)

        assertFalse(file.save(logger) { error("database") })
        assertEquals(listOf("EXPORT_FAILED", "EXPORT_NOT_REMOVED"), events)
    }

    @Test
    fun theEndOfTheAppIsNoFailure() = runTest {
        try {
            FakeFile("").save(logger) { throw CancellationException() }
            fail("It went on")
        } catch (_: CancellationException) {
            assertEquals(emptyList<String>(), events)
        }
    }
}
