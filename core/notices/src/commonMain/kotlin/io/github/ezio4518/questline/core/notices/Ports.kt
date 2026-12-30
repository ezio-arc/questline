package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.ClockStyle
import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * A [notice] in the words of the user.
 *
 * @property kindName what the settings of the phone call notifications like this one.
 */
data class NoticeCard(
    val notice: Notice,
    val kindName: String,
    val title: String,
    val text: String,
    val buttons: List<NoticeButton> = emptyList()
)

data class NoticeButton(val action: NoticeAction, val label: String)

enum class NoticeAction(val opensApp: Boolean) {
    DONE(opensApp = false),
    SNOOZE(opensApp = false),
    PUSH(opensApp = false),

    /** The app asks what the push needs to know. */
    PUSH_IN_APP(opensApp = true),

    /** Like a tap on the notification itself. */
    OPEN(opensApp = true)
}

/** Port for the notifications of the phone. */
interface Notifier {
    /**
     * Shows [card], or puts it in the place of the older one about the same thing.
     *
     * @return whether the user lets the app show it.
     */
    fun show(card: NoticeCard, isSilent: Boolean): Boolean

    /**
     * Puts [card] in the place of the older one without a sound. Nothing happens when that says the
     * same, or when the user has put it away.
     */
    fun refresh(card: NoticeCard)

    fun hide(notice: Notice)

    /** Takes away all but the ones with these [keys]. */
    fun keep(keys: Set<String>)
}

/** Port for the one alarm that wakes the app. */
fun interface AlarmClock {
    /** Replaces the alarm before. */
    fun wakeAt(instant: Instant)
}

/** Port for the screens of the app. */
fun interface AppInFront {
    /** Whether the user looks at them. */
    fun isSeen(): Boolean
}

/** Port for the setting of the device that says how it writes times. */
interface DeviceClock {
    val style: StateFlow<ClockStyle>

    /** To be called when the user can have changed it. */
    fun check()
}

/** @property time the reminder that the user put off. It ends together with that one. */
data class Snooze(val until: Instant, val time: LocalTime? = null)

/**
 * What has to outlive the app.
 *
 * @property next the moment that the alarm is set for. Once it is over, what was due since then
 * hasn't been said yet.
 * @property waiting the ids of what was still to come then. A flight can make it due before [next].
 * @property said the ids of the meetings that were said, because one can be added at short notice,
 * and of what had no room.
 * @property lastSound when a notification last made a sound.
 * @property soundOf the key of that one.
 * @property sentOn the day that [sent] counts for.
 * @property panelSaid when the app last said that the panel stopped.
 */
data class NoticeLog(
    val next: Instant? = null,
    val waiting: Set<String> = emptySet(),
    val said: Set<String> = emptySet(),
    val snoozed: Map<TaskId, Snooze> = emptyMap(),
    val lastSound: Instant? = null,
    val soundOf: String? = null,
    val sentOn: LocalDate? = null,
    val sent: Int = 0,
    val panelSaid: Instant? = null
)

/** Port for the place where the [NoticeLog] is kept. */
interface NoticeLogStore {
    suspend fun read(): NoticeLog

    suspend fun write(log: NoticeLog)
}
