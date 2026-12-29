package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.rules.Notice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalTime

class NoticeAnswerTest {
    private val task = Task(TaskId("a"), "Call", Tier.SIDE, Rank("i"), Instant.DISTANT_PAST)

    @Test
    fun aReminderBringsItsTaskBack() = assertEquals(
        NoticeAnswer(NoticeKind.REMINDER, NoticeAction.DONE, TaskId("a"), event = null),
        noticeAnswer(NoticeAction.DONE, Notice.Reminder(task, pushAsks = false).facts())
    )

    @Test
    fun aMeetingBringsItsEventBack() {
        val event = EventLink(
            EventId("e"),
            Instant.parse("2026-12-28T09:30:00Z"),
            Instant.parse("2026-12-28T10:00:00Z")
        )
        val notice = Notice.EventSoon(event, "Standup", LocalTime(15, 0), minutes = 10)

        assertEquals(
            NoticeAnswer(NoticeKind.EVENT_SOON, NoticeAction.OPEN, task = null, event),
            noticeAnswer(NoticeAction.OPEN, notice.facts())
        )
    }

    @Test
    fun aKindFromAnotherVersionIsNoAnswer() =
        assertNull(noticeAnswer(NoticeAction.OPEN, mapOf("kind" to "NEW_KIND")))
}
