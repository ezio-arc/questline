package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.PushEventId
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Refusal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class ActionTextsTest {
    private val today = LocalDate(2026, 12, 24)

    @Test
    fun aDayInsideASentence() {
        assertEquals("Moved to today", movedTo(today, today))
        assertEquals("Moved to tomorrow", movedTo(LocalDate(2026, 12, 25), today))
        assertEquals("Added to Mon 28 Dec", addedTo(LocalDate(2026, 12, 28), today))
    }

    @Test
    fun sinceWhenATaskIsPushed() {
        val words = ClassicWords
        assertEquals(
            "Pushed 3 times since Fri",
            words.pushedSince(3, LocalDate(2026, 12, 18), today)
        )
        assertEquals(
            "Pushed 3 times since 17 Dec",
            words.pushedSince(3, LocalDate(2026, 12, 17), today)
        )
        assertEquals("Pushed 3 times", words.pushedSince(3, null, today))
    }

    @Test
    fun theHeadingOfADay() {
        assertEquals("Tomorrow", LocalDate(2026, 12, 25).dayNameSeenFrom(today))
        assertEquals("Saturday", LocalDate(2026, 12, 26).dayNameSeenFrom(today))
        assertEquals("26 Dec", LocalDate(2026, 12, 26).shortText(today))
    }

    @Test
    fun everyRefusalSaysWhy() {
        val texts = Refusal.entries.map { GenZWords.refusal(it) }

        assertTrue(texts.none { it.isBlank() })
        assertEquals(
            "An estimate is 5 minutes to 8h",
            GenZWords.refusal(Refusal.ESTIMATE_OUT_OF_RANGE)
        )
    }

    @Test
    fun theHistorySaysWhoMovedTheTask() {
        val push = PushEvent(
            id = PushEventId("p"),
            taskId = TaskId("a"),
            at = Instant.fromEpochSeconds(0),
            fromDate = LocalDate(2026, 12, 21),
            toDate = LocalDate(2026, 12, 25),
            auto = false
        )
        assertEquals("Pushed from Mon 21 Dec", push.text(today))
        assertEquals("Not finished on Mon 21 Dec", push.copy(auto = true).text(today))
        assertEquals("Pushed from today", push.copy(fromDate = today).text(today))
    }

    @Test
    fun aDayWithoutAWinIsNotCounted() {
        val lines = listOf(0 to 3, 1 to 0, 2 to 1)
        assertEquals(
            listOf("3 left, wrap up?", "1 W today. wrap up?", "2 W's today. 1 left, wrap up?"),
            lines.map { (done, left) -> GenZWords.rituals.wrapUpLine(done, left) }
        )
        assertEquals(
            listOf("3 still open.", "1 done today.", "2 done today, 1 still open."),
            lines.map { (done, left) -> ClassicWords.rituals.wrapUpLine(done, left) }
        )
    }

    @Test
    fun theSettingsNameTheRealTimes() {
        assertEquals("Snooze 1h", NoticeTexts.snooze)
        assertEquals("30 minutes after you wake up", NoticeTexts.detail(NoticeKind.LOCK_IN))
        assertEquals("1 hour before you sleep", NoticeTexts.detail(NoticeKind.WRAP_UP))
    }

    @Test
    fun whatARepeatingTaskAsksAndSays() {
        assertEquals("Delete?", asQuestion(GenZWords.delete))
        assertEquals(
            "This task repeats. After “Only this one”, the next one still comes. " +
                "“All of them” ends the repeat.",
            GenZWords.whichOnes(isOneTask = true)
        )
        assertEquals(
            "Deleted. The next one is tomorrow",
            withNext("Deleted", LocalDate(2026, 12, 25), today)
        )
    }
}
