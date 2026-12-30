package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.rules.Thresholds

/** The texts around notifications. They are plain in every wording mode. */
object NoticeTexts {
    const val TITLE = "Notifications"
    const val REMINDERS = "Reminders"
    const val PANEL = "Edge panel stopped"
    const val PANEL_STOPPED = "Panel got switched off by your phone. Fix it?"
    const val PANEL_WORKS = "The panel works again. Open the app to get it back."
    const val FIX = "Fix"
    const val EVENTS = "Before a meeting"
    const val STARTS_SOON = "Starts soon"
    const val CALENDAR = "Calendar stopped"
    const val CALENDAR_STOPPED = "Questline can't see your meetings any more."
    const val RECONNECT = "Reconnect"

    private val thresholds = Thresholds()

    val snooze = "Snooze ${minutesText(thresholds.snooze.inWholeMinutes.toInt())}"

    const val ALLOWED = "Allowed"
    const val BLOCKED = "Blocked"
    const val ON_THIS_DEVICE = "On this device"
    const val ON_THIS_DEVICE_DETAIL = "Your device has to let the app show them."

    const val EXACT = "On the minute"
    const val EXACT_ON = "Yes"
    const val EXACT_OFF = "Can be late"
    const val EXACT_DETAIL = "Allow alarms, or a reminder can be up to an hour late."

    fun name(kind: NoticeKind, words: Words): String = when (kind) {
        NoticeKind.REMINDER -> REMINDERS
        NoticeKind.LOCK_IN -> words.rituals.name(Ritual.LOCK_IN)
        NoticeKind.WRAP_UP -> words.rituals.name(Ritual.WRAP_UP)
        NoticeKind.FINAL_BOSS -> words.notices.finalBoss
        NoticeKind.EVENT_SOON -> EVENTS
        NoticeKind.CALENDAR_BROKEN -> CALENDAR
        NoticeKind.PANEL_STOPPED -> PANEL
    }

    fun detail(kind: NoticeKind): String = when (kind) {
        NoticeKind.REMINDER -> "At the time that you set for a task"
        NoticeKind.LOCK_IN -> "${thresholds.lockInNudgeAfter.text()} after you wake up"
        NoticeKind.WRAP_UP -> "${thresholds.wrapUpNudgeBefore.text()} before you sleep"
        NoticeKind.FINAL_BOSS -> "In the morning, when a task needs a decision"
        NoticeKind.EVENT_SOON ->
            "${thresholds.headsUpBefore.text()} before it starts, when your calendar is on"

        NoticeKind.CALENDAR_BROKEN -> "In the morning, when the app may not read it any more"
        NoticeKind.PANEL_STOPPED -> "Once a day at most"
    }

    const val CLOSE = "Hide this message"

    fun problem(problem: NoticeProblem): String = when (problem) {
        NoticeProblem.BLOCKED -> "Your reminders can't ring. Tap to allow notifications."
        NoticeProblem.LATE -> "Your reminders can be late. Tap to allow alarms."
    }
}
