package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Storage
import io.github.ezio4518.questline.core.words.tasksAsCsv
import io.github.ezio4518.questline.core.words.words
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

/** What a file with the tasks is made of. */
class ExportSource(private val storage: Storage, private val settings: SettingsRepository) {
    suspend fun text(format: ExportFormat): String = when (format) {
        ExportFormat.JSON -> storage.asJson(Clock.System.now())
        ExportFormat.CSV -> tasksAsCsv(
            storage.allTasks(),
            settings.settings.first().wording.words,
            TimeZone.currentSystemDefault()
        )
    }
}
