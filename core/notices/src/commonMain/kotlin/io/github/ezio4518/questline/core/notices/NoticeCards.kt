package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.NoticeTexts
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.core.words.words

private val BOTH = listOf(false, true)

private val calendarButtons = listOf(NoticeButton(NoticeAction.OPEN, NoticeTexts.RECONNECT))

internal fun Words.card(notice: Notice, clock: ClockStyle): NoticeCard {
    val name = NoticeTexts.name(notice.kind, this)
    return when (notice) {
        is Notice.Reminder -> NoticeCard(
            notice = notice,
            kindName = name,
            title = notices.reminder(notice.task.title, notice.isLate),
            text = listOfNotNull(tier(notice.task.tier), notice.task.reminderTime?.text(clock))
                .joinToString(" · "),
            buttons = reminderButtons(notice.pushAsks)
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
                start = notice.startTime,
                style = clock
            ),
            text = NoticeTexts.STARTS_SOON
        )

        Notice.CalendarBroken -> NoticeCard(
            notice = notice,
            kindName = name,
            title = CalendarTexts.problem(CalendarProblem.NOT_ALLOWED),
            text = NoticeTexts.CALENDAR_STOPPED,
            buttons = calendarButtons
        )

        is Notice.PanelStopped -> NoticeCard(
            notice = notice,
            kindName = name,
            title = if (notice.isOverAgain) PanelTexts.TITLE else NoticeTexts.PANEL,
            text = if (notice.isOverAgain) NoticeTexts.PANEL_WORKS else NoticeTexts.PANEL_STOPPED,
            buttons = panelButtons(notice.isOverAgain)
        )
    }
}

/** All that a card can have, for a system that wants to know them before the first one is shown. */
val noticeButtonSets: List<List<NoticeButton>> =
    WordingMode.entries.flatMap { mode -> BOTH.map { mode.words.reminderButtons(pushAsks = it) } } +
        BOTH.map(::panelButtons) +
        listOf(calendarButtons)

private fun panelButtons(isOverAgain: Boolean) = listOf(
    NoticeButton(NoticeAction.OPEN, if (isOverAgain) PanelTexts.OPEN_APP else NoticeTexts.FIX)
)

private fun Words.reminderButtons(pushAsks: Boolean) = listOf(
    NoticeButton(NoticeAction.DONE, done),
    NoticeButton(NoticeAction.SNOOZE, NoticeTexts.snooze),
    NoticeButton(if (pushAsks) NoticeAction.PUSH_IN_APP else NoticeAction.PUSH, push)
)
