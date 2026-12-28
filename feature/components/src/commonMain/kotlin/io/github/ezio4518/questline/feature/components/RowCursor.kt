package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.TaskId
import kotlinx.coroutines.launch

/** The row that the keyboard is at, on a device with a keyboard and a pointer. */
@Stable
class RowCursor {
    internal var spot by mutableStateOf<RowSpot?>(null)
    internal val focus = FocusRequester()
    internal var isListening = false
        private set

    val task: TaskId? get() = spot?.task

    /** Keys go to the rows, which have to be on the screen. */
    fun listen() {
        isListening = true
        focus.requestFocus()
    }

    /** Something above the rows asks a question, and the keys are for that. */
    fun pause() {
        isListening = false
    }
}

/**
 * Null on a device for fingers. With one, rows are lower, a drag starts without holding, and a
 * right click opens the menu.
 */
val LocalRowCursor = staticCompositionLocalOf<RowCursor?> { null }

/** The size that a finger needs, or the smaller one for a pointer. */
internal val touchTarget: Dp
    @Composable get() = if (LocalRowCursor.current == null) 48.dp else 40.dp

/**
 * Lets the keyboard go through [rows] and act on them, where there is a [LocalRowCursor].
 *
 * @param rows from top to bottom, as they are in [list]. Their ids are the keys there.
 * @param content the list itself.
 */
@Composable
fun RowKeys(
    rows: List<TaskRowState>,
    list: LazyListState,
    onAction: (TaskAction) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cursor = LocalRowCursor.current
    val scope = rememberCoroutineScope()
    val keys = if (cursor == null) {
        Modifier
    } else {
        Modifier
            .onPreviewKeyEvent { event ->
                val step = rowStep(event.key, event.isAltPressed, cursor.task, rows)
                    ?.takeIf { cursor.isListening }
                if (step != null && event.type == KeyEventType.KeyDown) {
                    cursor.spot = rows.spotOf(step.task)
                    step.action?.let(onAction)
                    scope.launch { list.reveal(step.task.value, event.key != Key.DirectionUp) }
                }
                step != null
            }
            .focusRequester(cursor.focus)
            .focusable()
    }
    LaunchedEffect(rows) { cursor?.spot = cursor.spot?.after(rows) }
    Box(modifier.then(keys), propagateMinConstraints = true) { content() }
}

/** Where a task was when the cursor came to it. */
internal data class RowSpot(val task: TaskId, val index: Int, val place: Place) {
    /** Stays with the task. When that is done or gone, it goes to the one that took its place. */
    fun after(rows: List<TaskRowState>): RowSpot? {
        val same = rows.spotOf(task)
        if (same?.place == place) return same
        return (rows.getOrNull(index) ?: rows.lastOrNull())?.let { rows.spotOf(it.id) }
    }
}

internal fun List<TaskRowState>.spotOf(task: TaskId): RowSpot? {
    val index = indexOfFirst { it.id == task }
    return getOrNull(index)?.let { RowSpot(task, index, it.place) }
}

/**
 * What a key does.
 *
 * @property task where the cursor is afterwards.
 */
internal data class RowStep(val task: TaskId, val action: TaskAction? = null)

/** Null for a key that the rows don't use. */
internal fun rowStep(key: Key, isAlt: Boolean, at: TaskId?, rows: List<TaskRowState>): RowStep? {
    val row = rows.find { it.id == at }
    return when (key) {
        Key.DirectionUp, Key.DirectionDown -> {
            val direction = if (key == Key.DirectionUp) Direction.UP else Direction.DOWN
            if (isAlt) row?.moved(direction, rows) else rows.stepFrom(row, direction)
        }

        Key.Spacebar -> row?.let { RowStep(it.id, TaskAction.ChangeDone(it.id, !it.isDone)) }
        Key.DirectionRight -> row?.let { RowStep(it.id, it.swipeLeft) }
        else -> null
    }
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

/** Rows out of sight are not in the list yet, so it is looked for on the way. */
private suspend fun LazyListState.reveal(key: Any, isBelow: Boolean) {
    fun row() = layoutInfo.visibleItemsInfo.find { it.key == key }
    val page = layoutInfo.viewportSize.height / 2f
    while (row() == null) {
        if (scrollBy(if (isBelow) page else -page) == 0f) return
    }
    val row = row() ?: return
    val end = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val hiddenBelow = row.offset + row.size - end
    val hiddenAbove = layoutInfo.viewportStartOffset - row.offset
    when {
        // The heading above the first row comes along.
        row.index == 1 -> animateScrollToItem(0)
        hiddenBelow > 0 -> animateScrollBy(hiddenBelow.toFloat())
        hiddenAbove > 0 -> animateScrollBy(-hiddenAbove.toFloat())
    }
}
