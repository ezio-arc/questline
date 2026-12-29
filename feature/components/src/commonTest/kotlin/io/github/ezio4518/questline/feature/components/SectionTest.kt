package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SectionTest {
    private val start = listOf(
        section(Tier.MAIN, "a", "b"),
        section(Tier.SIDE, "c"),
        section(Tier.BONUS)
    )

    private fun section(tier: Tier, vararg ids: String) =
        Section(tier, ids.map { TaskRowState(TaskId(it), it, tier) })

    /** `ab|c|` is a and b in the first section, c in the second one and nothing in the third. */
    private fun List<Section<Tier>>.text() =
        joinToString("|") { section -> section.tasks.joinToString("") { it.title } }

    @Test
    fun aTaskTakesThePlaceOfWhatItIsDraggedOver() {
        val table = listOf(
            Triple("a", "b", "ba|c|"),
            Triple("b", "a", "ba|c|"),
            Triple("b", "SIDE", "a|bc|"),
            Triple("c", "SIDE", "abc||"),
            Triple("c", "BONUS", "ab||c"),
            Triple("a", "BONUS", "b|c|a"),
            Triple("c", "a", "cab||"),
            // Not above the first heading, and nothing for keys from elsewhere.
            Triple("a", "MAIN", "ab|c|"),
            Triple("a", "header", "ab|c|"),
            Triple("x", "b", "ab|c|")
        )
        for ((from, to, expected) in table) {
            assertEquals(expected, start.moved(from, to).text(), "$from to $to")
        }
    }

    @Test
    fun aTaskBetweenTheMeetingsOfADayIsOnThatDay() {
        val days = listOf(
            section(Tier.MAIN, "a"),
            section(Tier.SIDE, "b").copy(linesAbove = listOf("first", "second"))
        )
        assertEquals("|ab", days.moved("a", "SIDE").text())
        assertEquals("|ab", days.moved("a", "first").text())
        assertEquals("a|b", days.moved("b", "second").text())
        assertEquals("a|b", days.moved("b", "first").text())
        assertEquals("ab|", days.moved("b", "SIDE").text())
    }

    @Test
    fun eachPassedTaskGivesATickAndANewSectionAClearOne() {
        fun tick(from: String, to: String) = start.tickFor(from, start.moved(from, to))
        assertEquals(HapticFeedbackType.SegmentFrequentTick, tick("a", "b"))
        assertEquals(HapticFeedbackType.SegmentFrequentTick, tick("b", "a"))
        assertEquals(HapticFeedbackType.SegmentTick, tick("b", "SIDE"))
        assertNull(tick("a", "MAIN"))
    }

    @Test
    fun withoutAnOrderOnlyANewSectionGivesATick() {
        fun tick(from: String, to: String) =
            start.tickFor(from, start.moved(from, to), keepsOrder = false)
        assertNull(tick("a", "b"))
        assertEquals(HapticFeedbackType.SegmentTick, tick("b", "SIDE"))
    }

    @Test
    fun onlyWhatWasEmptyBeforeTheDragKeepsItsRoom() {
        val drag = SectionDrag(start, inHand = mutableStateOf(null))
        assertEquals(setOf(Tier.BONUS), drag.emptyAtFirst)
        drag.sections = drag.sections.moved("c", "BONUS")
        assertTrue(drag.isEmpty(Tier.SIDE))
        assertEquals(setOf(Tier.BONUS), drag.emptyAtFirst)
    }

    @Test
    fun aSpotIsTheSectionAndTheTaskAbove() {
        assertEquals(Spot(Tier.MAIN, below = null), start.spotOf("a"))
        assertEquals(Spot(Tier.MAIN, start.first().tasks.first()), start.spotOf("b"))
        assertNull(start.spotOf("x"))
    }

    @Test
    fun talkBackStepsLandBetweenTheRightTasks() {
        val tasks = section(Tier.SIDE, "a", "b", "c").tasks
        val belows = tasks.indices.map { index ->
            movesInside(Tier.SIDE, tasks, index).map { it.step to it.below?.value }
        }
        assertEquals(
            listOf(
                listOf(Direction.DOWN to "b"),
                listOf(Direction.UP to null, Direction.DOWN to "c"),
                listOf(Direction.UP to "a")
            ),
            belows
        )
    }
}
