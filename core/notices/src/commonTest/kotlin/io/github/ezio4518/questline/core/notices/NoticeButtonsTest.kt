package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.words
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

class NoticeButtonsTest {
    private val start = Instant.parse("2026-12-24T10:00:00Z")
    private val gym = Task(
        id = TaskId("gym"),
        title = "Gym",
        tier = Tier.SIDE,
        rank = Rank("n"),
        createdAt = start
    )
    private val notices = listOf(
        Notice.Reminder(gym, pushAsks = false),
        Notice.Reminder(gym, pushAsks = true),
        Notice.LockIn(main = 1),
        Notice.WrapUp(done = 1, left = 1),
        Notice.FinalBoss(listOf("Gym")),
        Notice.EventSoon(
            EventLink(EventId("standup"), start, start + 1.hours),
            "Standup",
            LocalTime(10, 0)
        ),
        Notice.CalendarBroken,
        Notice.PanelStopped(isOverAgain = false),
        Notice.PanelStopped(isOverAgain = true)
    )

    @Test
    fun theSystemKnowsAllButtonsBeforeTheFirstNotice() {
        assertEquals(NoticeKind.entries.toSet(), notices.map { it.kind }.toSet())
        for (mode in WordingMode.entries) {
            for (buttons in notices.map { mode.words.card(it, ClockStyle.HOURS_12).buttons }) {
                if (buttons.isNotEmpty()) assertContains(noticeButtonSets, buttons)
            }
        }
    }
}
