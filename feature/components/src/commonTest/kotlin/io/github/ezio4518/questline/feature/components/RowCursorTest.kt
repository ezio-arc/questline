package io.github.ezio4518.questline.feature.components

import androidx.compose.ui.input.key.Key
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RowCursorTest {
    private val visa = row("visa")
    private val gym = row("gym")
    private val taxes = row("taxes", Tier.SIDE)
    private val done = row("done").copy(outcome = Outcome.entries.first(), place = Place.DONE)
    private val rows = listOf(visa, gym, taxes, done)

    @Test
    fun downStartsAtTheTop() = assertEquals(RowStep(visa.id), press(Key.DirectionDown, at = null))

    @Test
    fun upStartsAtTheBottom() = assertEquals(RowStep(done.id), press(Key.DirectionUp, at = null))

    @Test
    fun itStopsAtBothEnds() {
        assertEquals(RowStep(visa.id), press(Key.DirectionUp, visa))
        assertEquals(RowStep(done.id), press(Key.DirectionDown, done))
    }

    @Test
    fun spaceFinishesATaskAndOpensItAgain() {
        val finish = TaskAction.ChangeDone(visa.id, true)
        assertEquals(RowStep(visa.id, finish), press(Key.Spacebar, visa))
        val reopen = TaskAction.ChangeDone(done.id, false)
        assertEquals(RowStep(done.id, reopen), press(Key.Spacebar, done))
    }

    @Test
    fun altAndRightPushOnlyWhatIsOpenToday() {
        val push = RowStep(visa.id, TaskAction.Push(visa.id))
        assertEquals(push, press(Key.DirectionRight, visa, isAlt = true))
        assertEquals(RowStep(done.id), press(Key.DirectionRight, done, isAlt = true))
    }

    @Test
    fun rightAloneIsNotForTheRows() = assertNull(press(Key.DirectionRight, visa))

    @Test
    fun enterOpensTheTask() =
        assertEquals(RowStep(visa.id, TaskAction.Open(visa.id)), press(Key.Enter, visa))

    @Test
    fun theCursorStaysWithATaskThatMoves() {
        val spot = rows.spotOf(gym.id)
        assertEquals(RowSpot(gym.id, 0, Place.TODAY), spot?.after(listOf(gym, visa, taxes, done)))
    }

    @Test
    fun theCursorGoesOnWhenItsTaskIsDoneOrGone() {
        val spot = rows.spotOf(visa.id)
        val finished = visa.copy(outcome = Outcome.entries.first(), place = Place.DONE)
        assertEquals(gym.id, spot?.after(listOf(gym, taxes, finished, done))?.task)
        assertEquals(gym.id, rows.spotOf(taxes.id)?.after(listOf(visa, gym))?.task)
        assertNull(spot?.after(emptyList()))
    }

    @Test
    fun theCursorGoesToTheDoneTasksOnlyWhenNothingIsOpen() {
        val finished = taxes.copy(outcome = Outcome.entries.first(), place = Place.DONE)
        val spot = rows.spotOf(taxes.id)
        assertEquals(gym.id, spot?.after(listOf(visa, gym, finished, done))?.task)
        assertEquals(done.id, spot?.after(listOf(finished, done))?.task)
    }

    @Test
    fun aHeldKeyActsOnlyOnce() {
        val cursor = RowCursor().also { it.rows = rows }
        val space = RowKey(Key.Spacebar)
        cursor.goTo(visa.id)
        assertNotNull(cursor.press(space))
        assertNull(cursor.press(space))
        cursor.release()
        assertNotNull(cursor.press(space))

        val down = RowKey(Key.DirectionDown)
        assertEquals(gym.id, cursor.press(down)?.task)
        assertEquals(taxes.id, cursor.press(down)?.task)
    }

    @Test
    fun aRowOutOfSightIsLookedForOnItsOwnSide() {
        assertEquals(Direction.DOWN, directionTo(index = 9, inSight = listOf(3, 4)))
        assertEquals(Direction.UP, directionTo(index = 1, inSight = listOf(3, 4)))
        assertNull(directionTo(index = 1, inSight = emptyList()))
    }

    @Test
    fun altMovesATaskInsideItsTier() {
        val up = TaskAction.Move(gym.id, Tier.MAIN, below = null, Direction.UP)
        assertEquals(RowStep(gym.id, up), press(Key.DirectionUp, gym, isAlt = true))
        assertEquals(RowStep(gym.id), press(Key.DirectionDown, gym, isAlt = true))
        assertEquals(RowStep(done.id), press(Key.DirectionUp, done, isAlt = true))
    }

    @Test
    fun otherKeysAreNotForTheRows() {
        assertNull(press(Key.A, visa))
        assertNull(press(Key.Spacebar, at = null))
        assertNull(press(Key.Spacebar, visa, isAlt = true))
        assertNull(press(Key.Enter, visa, isAlt = true))
        assertNull(rowStep(RowKey(Key.DirectionRight, true, hasOther = true), visa.id, rows))
        assertNull(rowStep(RowKey(Key.DirectionDown, hasOther = true), visa.id, rows))
        assertNull(rowStep(RowKey(Key.DirectionDown), at = null, rows = emptyList()))
    }

    private fun press(key: Key, at: TaskRowState?, isAlt: Boolean = false) =
        rowStep(RowKey(key, isAlt), at?.id, rows)

    private fun row(id: String, tier: Tier = Tier.MAIN) = TaskRowState(TaskId(id), id, tier)
}
