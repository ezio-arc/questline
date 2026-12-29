@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.RecordingLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import platform.Foundation.NSFileManager

/** The build gives this test a home folder of its own. */
class RealFilesTest {
    @Test
    fun theFilesOfTheAppAreMadeAndOpened() = runTest {
        val folder = appFolder()
        check("test-home" in folder) { "This is the folder of a real user" }
        val files = NSFileManager.defaultManager
        files.removeItemAtPath(folder, null)

        val settings = openSettingsRepository(RecordingLogger())
        assertTrue(settings.update { it.copy(theme = ThemeMode.LIGHT) })
        val storage = openStorage(settings)
        val now =
            Now(Instant.parse("2026-12-25T08:00:00Z"), TimeZone.UTC, Settings().dayBoundary)
        storage.tasks.run(
            Command.Add(NewTask(TaskDetails("Visa"), now.today)),
            Settings(),
            RuleContext(now) { Uuid.random().toString() }
        )

        assertEquals(ThemeMode.LIGHT, settings.read().theme)
        assertEquals(listOf("Visa"), storage.tasks.state.first().tasks.map { it.title })
        for (name in listOf(SETTINGS_NAME, DATABASE_NAME)) {
            assertTrue(files.fileExistsAtPath("$folder/$name"), name)
        }
    }
}
