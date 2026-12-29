package io.github.ezio4518.questline.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.words.NoticeTexts
import io.github.ezio4518.questline.core.words.words
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** From versions before each kind had a channel of its own. */
private const val OLD_CHANNEL = "reminders"

/** Android keeps what the user chose for a channel under this id, so it must never change. */
internal val NoticeKind.channel: String
    get() = when (this) {
        NoticeKind.REMINDER -> "reminder"
        NoticeKind.LOCK_IN -> "lock_in"
        NoticeKind.WRAP_UP -> "wrap_up"
        NoticeKind.FINAL_BOSS -> "final_boss"
        NoticeKind.EVENT_SOON -> "event_soon"
        NoticeKind.CALENDAR_BROKEN -> "calendar_broken"
        NoticeKind.PANEL_STOPPED -> "panel_stopped"
    }

private val NoticeKind.importance: Int
    get() = when (this) {
        NoticeKind.REMINDER -> NotificationManager.IMPORTANCE_HIGH
        NoticeKind.PANEL_STOPPED -> NotificationManager.IMPORTANCE_LOW
        else -> NotificationManager.IMPORTANCE_DEFAULT
    }

object NoticeChannels {
    /**
     * Before the first notification, so that the user finds all kinds in the phone's settings. Runs
     * as long as the app does, because the names follow the wording.
     */
    suspend fun follow(context: Context, settings: SettingsRepository) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(OLD_CHANNEL)
        settings.settings.map { it.wording.words }.distinctUntilChanged().collect { words ->
            for (kind in NoticeKind.entries) manager.open(kind, NoticeTexts.name(kind, words))
        }
    }
}

/** Android changes only the name of a channel that is there already. */
internal fun NotificationManager.open(kind: NoticeKind, name: String) =
    createNotificationChannel(NotificationChannel(kind.channel, name, kind.importance))
