package io.github.ezio4518.questline.feature.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.components.theme.Spacing
import sh.calvin.reorderable.ReorderableItem

/**
 * The open tasks below one heading, from top to bottom. [key] is a tier or a day.
 *
 * @property linesAbove the keys of what stands between the heading and the tasks. No other line of
 * the list has one of them.
 */
@Immutable
data class Section<K>(
    val key: K,
    val tasks: List<TaskRowState>,
    val linesAbove: List<String> = emptyList()
) {
    /** The key of the heading in the list on the screen. */
    internal val headingKey: String get() = key.toString()
}

/** Where a task is: in the section [key], below the task [below], or on top when that is null. */
internal data class Spot<K>(val key: K, val below: TaskRowState?)

internal fun <K> List<Section<K>>.spotOf(taskKey: Any): Spot<K>? = firstNotNullOfOrNull { section ->
    val index = section.tasks.indexOfFirst { it.id.value == taskKey }
    if (index < 0) null else Spot(section.key, section.tasks.getOrNull(index - 1))
}

/**
 * The sections after the task [from] took the place of [to], which is another task, a heading or
 * one of its lines. Past a heading, the task is in the next section. Nothing goes above the first
 * heading.
 */
internal fun <K> List<Section<K>>.moved(from: Any, to: Any): List<Section<K>> {
    val tasks = flatMap { it.tasks }.associateBy<TaskRowState, Any> { it.id.value }
    val lines: List<Any> = flatMap { section ->
        listOf(section.headingKey) + section.linesAbove + section.tasks.map { it.id.value }
    }
    val target = lines.indexOf(to)
    if (target < 1 || from !in tasks) return this

    val order = lines.toMutableList().apply {
        remove(from)
        add(target, from)
    }
    val headings = map { order.indexOf(it.headingKey) } + order.size
    return mapIndexed { index, section ->
        val inside = order.subList(headings[index] + 1, headings[index + 1])
        section.copy(tasks = inside.mapNotNull(tasks::get))
    }
}

/**
 * A heading and its rows, as items of the LazyColumn around them. A column inside a column would
 * build every row, also those below the screen.
 *
 * The key ties a row to its task. Without it, a done task would redraw all the rows below it.
 *
 * @param moves the steps that the menu and TalkBack offer in place of a drag.
 * @param lineAbove draws the line at that place of [Section.linesAbove].
 */
fun <K> LazyListScope.section(
    key: K,
    drag: SectionDrag<K>,
    onAction: (TaskAction) -> Unit,
    heading: @Composable (Section<K>, Modifier) -> Unit,
    empty: @Composable (Modifier) -> Unit,
    moves: (List<TaskRowState>, Int) -> List<TaskAction.Move> = { _, _ -> emptyList() },
    lineAbove: @Composable (Int) -> Unit = {}
) {
    val section = drag.sections.first { it.key == key }
    // Not to be dragged themselves, but a task has to notice that it goes past.
    item(key = section.headingKey, contentType = "heading") {
        ReorderableItem(
            state = drag.lazyList,
            key = section.headingKey,
            modifier = Modifier.fillMaxWidth().marked(drag.landing == key),
            animateItemModifier = moving()
        ) {
            heading(section, Modifier)
        }
    }
    itemsIndexed(section.linesAbove, { _, line -> line }, { _, _ -> "line" }) { index, line ->
        ReorderableItem(drag.lazyList, line, animateItemModifier = moving()) { lineAbove(index) }
    }
    itemsIndexed(section.tasks, { _, task -> task.id.value }, { _, _ -> "task" }) { index, task ->
        DraggedRow(task, drag, onAction, moves(section.tasks, index))
    }
    if (key in drag.emptyAtFirst) {
        item(key = "${section.headingKey} empty", contentType = "empty") {
            empty(moving().alpha(if (section.tasks.isEmpty()) 1f else 0f))
        }
    }
}

@Composable
private fun <K> LazyItemScope.DraggedRow(
    task: TaskRowState,
    drag: SectionDrag<K>,
    onAction: (TaskAction) -> Unit,
    moves: List<TaskAction.Move>
) {
    val haptics = LocalHapticFeedback.current
    // The gesture keeps the callbacks of the row's first touch, and each save makes a new drag.
    val currentDrag by rememberUpdatedState(drag)
    ReorderableItem(
        state = drag.lazyList,
        key = task.id.value,
        modifier = Modifier.padding(bottom = Spacing.s),
        animateItemModifier = moving()
    ) { isLifted ->
        val onLift = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentDrag.lifted = task.id
        }
        val onDrop = { currentDrag.onDropped(task.id) }
        val handle = if (LocalRowCursor.current == null) {
            Modifier.longPressDraggableHandle(
                onDragStarted = { onLift() },
                onDragStopped = onDrop
            )
        } else {
            Modifier.draggableHandle(onDragStarted = { onLift() }, onDragStopped = onDrop)
        }
        TaskRow(task, onAction, drag = RowDrag(handle, isLifted), moves = moves)
    }
}

/** A line below the heading of the section that a lifted row would go to. */
@Composable
private fun Modifier.marked(isLanding: Boolean): Modifier {
    val color = MaterialTheme.colorScheme.primary
    return if (!isLanding) {
        this
    } else {
        drawBehind {
            val thickness = 2.dp.toPx()
            val y = size.height - thickness / 2
            drawLine(color, Offset(0f, y), Offset(size.width, y), thickness)
        }
    }
}

private const val MOVE_MS = 400

/** A finished row slides to its new place in 400 ms, unless the phone has animations off. */
internal fun LazyItemScope.moving(): Modifier = Modifier.animateItem(
    fadeInSpec = tween(MOVE_MS),
    placementSpec = tween(MOVE_MS),
    fadeOutSpec = tween(MOVE_MS)
)
