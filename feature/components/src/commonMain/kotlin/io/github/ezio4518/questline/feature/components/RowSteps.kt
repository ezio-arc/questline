package io.github.ezio4518.questline.feature.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import io.github.ezio4518.questline.core.model.TaskId

/**
 * What a key does.
 *
 * @property task where the cursor is afterwards.
 */
internal data class RowStep(val task: TaskId, val action: TaskAction? = null)

/** @property hasOther another key than ⌥ is down with it, so it is a shortcut of something else. */
internal data class RowKey(val key: Key, val isAlt: Boolean = false, val hasOther: Boolean = false)

internal fun KeyEvent.toRowKey() =
    RowKey(key, isAltPressed, hasOther = isMetaPressed || isCtrlPressed || isShiftPressed)

/** Null for a key that the rows don't use. */
internal fun rowStep(pressed: RowKey, at: TaskId?, rows: List<TaskRowState>): RowStep? {
    val row = rows.find { it.id == at }
    val direction = when (pressed.key) {
        Key.DirectionUp -> Direction.UP
        Key.DirectionDown -> Direction.DOWN
        else -> null
    }
    return when {
        pressed.hasOther -> null
        direction == null -> row?.stepOf(pressed)
        pressed.isAlt -> row?.moved(direction, rows)
        else -> rows.stepFrom(row, direction)
    }
}

private fun TaskRowState.stepOf(pressed: RowKey): RowStep? = when (pressed) {
    RowKey(Key.Spacebar) -> RowStep(id, TaskAction.ChangeDone(id, !isDone))
    RowKey(Key.DirectionRight, isAlt = true) -> RowStep(id, swipeLeft)
    RowKey(Key.Enter) -> RowStep(id, TaskAction.Open(id))
    else -> null
}

private fun List<TaskRowState>.stepFrom(row: TaskRowState?, direction: Direction): RowStep? {
    val next = when (direction) {
        Direction.UP -> if (row == null) lastOrNull() else getOrNull(indexOf(row) - 1)
        Direction.DOWN -> getOrNull(indexOf(row) + 1)
    }
    return (next ?: row)?.let { RowStep(it.id) }
}

private fun TaskRowState.moved(direction: Direction, rows: List<TaskRowState>): RowStep {
    val tasks = rows.filter { it.tier == tier && it.place == place }
    val move = movesInside(tier, tasks, tasks.indexOf(this)).find { it.step == direction }
    return RowStep(id, move.takeIf { place == Place.TODAY })
}

/**
 * The way to the row at [index] from the rows [inSight]. Null when there are none, so nothing tells
 * it.
 */
internal fun directionTo(index: Int, inSight: List<Int>): Direction? = when {
    inSight.isEmpty() -> null
    index > inSight.last() -> Direction.DOWN
    else -> Direction.UP
}
