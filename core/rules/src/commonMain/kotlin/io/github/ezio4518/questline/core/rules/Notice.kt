package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Task
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

/** Something that the app says by itself. */
sealed interface Notice {
    val kind: NoticeKind

    /** Two with the same key are about the same thing, so the newer one replaces the older one. */
    val key: String get() = kind.name

    /** @property pushAsks whether a push needs an answer first, which only the app can ask for. */
    data class Reminder(val task: Task, val pushAsks: Boolean) : Notice {
        override val kind get() = NoticeKind.REMINDER
        override val key get() = task.id.value
    }

    /** @property meetings zero also when the calendar isn't known. */
    data class LockIn(val main: Int, val meetings: Int = 0) : Notice {
        override val kind get() = NoticeKind.LOCK_IN
    }

    data class WrapUp(val done: Int, val left: Int) : Notice {
        override val kind get() = NoticeKind.WRAP_UP
    }

    /** @property titles the tasks that need a decision, at least one. */
    data class FinalBoss(val titles: List<String>) : Notice {
        override val kind get() = NoticeKind.FINAL_BOSS
    }

    /** @property minutes how long until it starts. */
    data class EventSoon(
        val event: EventLink,
        val title: String,
        val startTime: LocalTime,
        val minutes: Int
    ) : Notice {
        override val kind get() = NoticeKind.EVENT_SOON

        // All the days of a repeating event have the same id.
        override val key get() = "event ${event.id.value} ${event.start.epochSeconds}"
    }

    data object CalendarBroken : Notice {
        override val kind get() = NoticeKind.CALENDAR_BROKEN
    }

    /**
     * Comes from the phone and is in no [agenda].
     *
     * @property isOverAgain we had stopped the panel ourselves, and it only needs the app to come back.
     */
    data class PanelStopped(val isOverAgain: Boolean = false) : Notice {
        override val kind get() = NoticeKind.PANEL_STOPPED
    }
}

/**
 * A [notice] and when it is due.
 *
 * @property until when it is too late to say it, for example because the phone was off.
 */
data class Planned(val at: Instant, val notice: Notice, val until: Instant = Instant.DISTANT_FUTURE)

/** A day full of meetings still has room for the evening. */
val Notice.takesRoom: Boolean get() = this !is Notice.EventSoon

/**
 * What may be said when there is [room] for so many today, and then the rest. What the user asked for
 * always may, but a reminder takes up room.
 */
fun List<Notice>.fitInto(room: Int): Pair<List<Notice>, List<Notice>> {
    val (asked, others) = partition { it is Notice.Reminder || it is Notice.EventSoon }
    val left = (room - asked.count { it.takesRoom }).coerceAtLeast(0)
    return asked + others.take(left) to others.drop(left)
}
