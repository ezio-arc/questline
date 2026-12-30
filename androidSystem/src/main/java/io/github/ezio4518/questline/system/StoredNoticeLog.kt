package io.github.ezio4518.questline.system

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.NoticeLog
import io.github.ezio4518.questline.core.notices.NoticeLogStore
import io.github.ezio4518.questline.core.notices.Snooze
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The backup rules of the app leave this file out. On a new phone its times would be wrong. */
internal const val NOTICES_FILE = "notices"

private const val NEXT = "next"
private const val LAST_SOUND = "last_sound"
private const val SENT_ON = "sent_on"
private const val SENT = "sent"
private const val PANEL_SAID = "panel_said"
private const val SNOOZED = "snoozed:"
private const val SNOOZED_TIME = "snoozed_time:"
private const val WAITING = "waiting"
private const val SAID = "said"
private const val SOUND_OF = "sound_of"

class StoredNoticeLog(private val context: Context) : NoticeLogStore {
    private val prefs get() = context.getSharedPreferences(NOTICES_FILE, Context.MODE_PRIVATE)

    override suspend fun read(): NoticeLog = withContext(Dispatchers.IO) {
        val prefs = prefs
        NoticeLog(
            next = prefs.instant(NEXT),
            waiting = prefs.getStringSet(WAITING, null).orEmpty().toSet(),
            said = prefs.getStringSet(SAID, null).orEmpty().toSet(),
            snoozed = prefs.all.keys.filter { it.startsWith(SNOOZED) }.mapNotNull { key ->
                val task = key.removePrefix(SNOOZED)
                prefs.instant(key)?.let { TaskId(task) to Snooze(it, prefs.time(task)) }
            }.toMap(),
            lastSound = prefs.instant(LAST_SOUND),
            soundOf = prefs.getString(SOUND_OF, null),
            sentOn = prefs.getString(SENT_ON, null)?.let(LocalDate.Formats.ISO::parseOrNull),
            sent = prefs.getInt(SENT, 0),
            panelSaid = prefs.instant(PANEL_SAID)
        )
    }

    override suspend fun write(log: NoticeLog) = withContext(Dispatchers.IO) {
        val old = prefs.all.keys.filter { it.startsWith(SNOOZED) || it.startsWith(SNOOZED_TIME) }
        prefs.edit(commit = true) {
            old.forEach(::remove)
            put(NEXT, log.next)
            putStringSet(WAITING, log.waiting)
            putStringSet(SAID, log.said)
            put(LAST_SOUND, log.lastSound)
            putString(SOUND_OF, log.soundOf)
            putString(SENT_ON, log.sentOn?.toString())
            putInt(SENT, log.sent)
            put(PANEL_SAID, log.panelSaid)
            log.snoozed.forEach { (task, snooze) ->
                put(SNOOZED + task.value, snooze.until)
                putString(SNOOZED_TIME + task.value, snooze.time?.toString())
            }
        }
    }
}

private fun SharedPreferences.instant(key: String): Instant? =
    if (contains(key)) Instant.fromEpochMilliseconds(getLong(key, 0)) else null

/** An older version of the app didn't write it. */
private fun SharedPreferences.time(task: String): LocalTime? =
    getString(SNOOZED_TIME + task, null)?.let(LocalTime.Formats.ISO::parseOrNull)

private fun SharedPreferences.Editor.put(key: String, instant: Instant?) {
    if (instant == null) remove(key) else putLong(key, instant.toEpochMilliseconds())
}
