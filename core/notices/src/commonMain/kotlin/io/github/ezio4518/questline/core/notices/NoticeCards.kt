package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.NoticeTexts
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.text

internal fun Words.card(notice: Notice): NoticeCard {
    val name = NoticeTexts.name(notice.kind, this)
    return when (notice) {
        is Notice.Reminder -> NoticeCard(
            notice = notice,
            kindName = name,
            title = notices.reminder(notice.task.title),
            text = listOfNotNull(tier(notice.task.tier), notice.task.reminderTime?.text())
                .joinToString(" · "),
            buttons = reminderButtons(notice)
        )

        is Notice.LockIn ->
            NoticeCard(
                notice,
                name,
                rituals.name(Ritual.LOCK_IN),
                rituals.lockInLine(notice.main, notice.meetings)
            )

        is Notice.WrapUp -> NoticeCard(
            notice = notice,
            kindName = name,
            title = rituals.name(Ritual.WRAP_UP),
            text = rituals.wrapUpLine(notice.done, notice.left)
        )

        is Notice.FinalBoss ->
            NoticeCard(notice, name, notices.finalBoss, notices.finalBossLine(notice.titles))

        is Notice.EventSoon -> NoticeCard(
            notice = notice,
            kindName = name,
            title = notices.eventSoon(
                title = notice.title.ifBlank { CalendarTexts.NO_TITLE },
                minutes = notice.minutes
            ),
            text = notice.startTime.text()
        )

        Notice.CalendarBroken -> NoticeCard(
            notice = notice,
            kindName = name,
            title = CalendarTexts.problem(CalendarProblem.NOT_ALLOWED),
            text = NoticeTexts.CALENDAR_STOPPED,
            buttons = listOf(NoticeButton(NoticeAction.OPEN, NoticeTexts.RECONNECT))
        )

        is Notice.PanelStopped -> NoticeCard(
            notice = notice,
            kindName = name,
            title = if (notice.isOverAgain) PanelTexts.TITLE else NoticeTexts.PANEL,
            text = if (notice.isOverAgain) NoticeTexts.PANEL_WORKS else NoticeTexts.PANEL_STOPPED,
            buttons = listOf(
                NoticeButton(
                    NoticeAction.OPEN,
                    if (notice.isOverAgain) PanelTexts.OPEN_APP else NoticeTexts.FIX
                )
            )
        )
    }
}

private fun Words.reminderButtons(notice: Notice.Reminder) = listOf(
    NoticeButton(NoticeAction.DONE, done),
    NoticeButton(NoticeAction.SNOOZE, NoticeTexts.snooze),
    NoticeButton(if (notice.pushAsks) NoticeAction.PUSH_IN_APP else NoticeAction.PUSH, push)
)
