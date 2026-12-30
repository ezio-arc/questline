@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.UsageNotes
import io.github.ezio4518.questline.core.analytics.UsageNotesStore
import io.github.ezio4518.questline.core.data.appFolder
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.NoticeLog
import io.github.ezio4518.questline.core.notices.NoticeLogStore
import io.github.ezio4518.questline.core.notices.Snooze
import kotlin.time.Instant
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

private val json = Json { ignoreUnknownKeys = true }

/** A small file beside the tasks. One that can't be read counts as [empty]. */
private class NotesFile<T>(
    private val name: String,
    private val format: KSerializer<T>,
    private val empty: T
) {
    private val path get() = "${appFolder()}/$name"

    suspend fun read(): T = withContext(Dispatchers.IO) {
        val text = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
        try {
            text?.let { json.decodeFromString(format, it) } ?: empty
        } catch (_: IllegalArgumentException) {
            empty
        }
    }

    suspend fun write(notes: T) {
        withContext(Dispatchers.IO) {
            NSString.create(string = json.encodeToString(format, notes))
                .writeToFile(path, atomically = true, NSUTF8StringEncoding, null)
        }
    }
}

internal class UsageNotesOnMac(name: String = "usage.json") : UsageNotesStore {
    private val file = NotesFile(name, UsageNotes.serializer(), UsageNotes())

    override suspend fun read() = file.read()

    override suspend fun write(notes: UsageNotes) = file.write(notes)
}

/** @property snoozedTimes the reminders of the tasks in [snoozed]. An older version didn't write them. */
@Serializable
private data class SavedNoticeLog(
    val next: Instant? = null,
    val waiting: Set<String> = emptySet(),
    val said: Set<String> = emptySet(),
    val snoozed: Map<String, Instant> = emptyMap(),
    val snoozedTimes: Map<String, LocalTime> = emptyMap(),
    val lastSound: Instant? = null,
    val soundOf: String? = null,
    val sentOn: LocalDate? = null,
    val sent: Int = 0,
    val panelSaid: Instant? = null
)

internal class NoticeLogOnMac(name: String = "notices.json") : NoticeLogStore {
    private val file = NotesFile(name, SavedNoticeLog.serializer(), SavedNoticeLog())

    override suspend fun read(): NoticeLog = file.read().run {
        NoticeLog(
            next = next,
            waiting = waiting,
            said = said,
            snoozed = snoozed.entries.associate { (task, until) ->
                TaskId(task) to Snooze(until, snoozedTimes[task])
            },
            lastSound = lastSound,
            soundOf = soundOf,
            sentOn = sentOn,
            sent = sent,
            panelSaid = panelSaid
        )
    }

    override suspend fun write(log: NoticeLog) = file.write(log.toSaved())
}

private fun NoticeLog.toSaved() = SavedNoticeLog(
    next = next,
    waiting = waiting,
    said = said,
    snoozed = snoozed.entries.associate { (task, snooze) -> task.value to snooze.until },
    snoozedTimes = snoozed.entries
        .mapNotNull { (task, snooze) -> snooze.time?.let { task.value to it } }.toMap(),
    lastSound = lastSound,
    soundOf = soundOf,
    sentOn = sentOn,
    sent = sent,
    panelSaid = panelSaid
)
