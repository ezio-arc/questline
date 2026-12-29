package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.TaskId
import kotlinx.coroutines.launch

private val BACK_TO_ROWS = setOf(Key.Escape, Key.DirectionUp, Key.DirectionDown)

/** The row that the keyboard is at, on a device with a keyboard and a pointer. */
@Stable
class RowCursor {
    internal var spot by mutableStateOf<RowSpot?>(null)
    internal var isListening by mutableStateOf(false)
        private set

    /** Goes up with each call of [listen]. */
    internal var calls by mutableIntStateOf(0)
        private set

    /** Null while there are no rows. False also when something inside the rows has the focus. */
    internal var hasFocus by mutableStateOf<Boolean?>(null)

    /** From top to bottom, for the time that they are on the screen. */
    internal var rows: List<TaskRowState> = emptyList()

    /** The key that acted last and is still down. It repeats, and would finish a whole list. */
    private var held: Key? = null

    val task: TaskId? get() = spot?.task

    /** Keys go to the rows. */
    fun listen() {
        isListening = true
        calls++
    }

    /** Something above the rows asks a question, and the keys are for that. */
    fun pause() {
        isListening = false
    }

    /** The keys go on from [task], which the pointer pressed. */
    internal fun goTo(task: TaskId) {
        spot = rows.spotOf(task) ?: return
        listen()
    }

    /** What a [key] that went down does now, or null. */
    internal fun press(key: RowKey): RowStep? {
        val step = rowStep(key, task, rows)?.takeIf { it.action == null || held != key.key }
        if (step != null) {
            if (step.action != null) held = key.key
            spot = rows.spotOf(step.task)
        }
        return step
    }

    internal fun release() {
        held = null
    }

    internal companion object {
        /** For the way back from another screen. */
        val Saver = listSaver<RowCursor, Any>(
            save = { cursor ->
                cursor.spot?.let { listOf(it.task.value, it.index, it.place.name) }.orEmpty()
            },
            restore = { (task, index, place) ->
                RowCursor().apply {
                    spot =
                        RowSpot(
                            TaskId(task as String),
                            index as Int,
                            Place.valueOf(place as String)
                        )
                }
            }
        )
    }
}

/**
 * Null on a device for fingers. With one, rows are lower, a drag starts without holding, and a
 * right click opens the menu.
 */
val LocalRowCursor = staticCompositionLocalOf<RowCursor?> { null }

/**
 * Gives [content] a [LocalRowCursor] of its own where there is a keyboard. When something else than
 * the rows has the keys, Esc and the arrows bring them back.
 *
 * @param isAsked something above [content] waits for an answer.
 */
@Composable
fun RowCursorHost(
    hasKeyboard: Boolean,
    isAsked: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val own = rememberSaveable(saver = RowCursor.Saver) { RowCursor() }
    val cursor = own.takeIf { hasKeyboard }
    LaunchedEffect(cursor, isAsked) { if (isAsked) cursor?.pause() else cursor?.listen() }
    CompositionLocalProvider(LocalRowCursor provides cursor) {
        Box(
            modifier = modifier.onKeyEvent {
                val isUsed = it.key in BACK_TO_ROWS &&
                    it.type == KeyEventType.KeyDown &&
                    cursor?.hasFocus == false
                if (isUsed) cursor.listen()
                isUsed
            },
            propagateMinConstraints = true
        ) {
            content()
        }
    }
}

/** The size that a finger needs, or the smaller one for a pointer. */
internal val touchTarget: Dp
    @Composable get() = if (LocalRowCursor.current == null) 48.dp else 40.dp

internal val rowHeight: Dp
    @Composable get() = if (LocalRowCursor.current == null) 56.dp else 44.dp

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
    val keys = LocalRowCursor.current?.let { keysFor(it, rows, list, onAction) } ?: Modifier
    Box(modifier.then(keys), propagateMinConstraints = true) { content() }
}

@Composable
private fun keysFor(
    cursor: RowCursor,
    rows: List<TaskRowState>,
    list: LazyListState,
    onAction: (TaskAction) -> Unit
): Modifier {
    val cheers = LocalCheers.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    // The place of a row is known only once its action is saved and the new rows are there.
    var hasActed by remember { mutableStateOf(false) }
    SideEffect { cursor.rows = rows }
    LaunchedEffect(cursor.calls) { if (cursor.isListening) focus.requestFocus() }
    LaunchedEffect(rows) {
        cursor.spot = cursor.spot?.after(rows)
        if (hasActed) {
            hasActed = false
            withFrameNanos {}
            cursor.task?.let { list.reveal(rows, it) }
        }
    }
    DisposableEffect(cursor) { onDispose { cursor.hasFocus = null } }
    return Modifier
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyUp) cursor.release()
            val key = event.toRowKey()
            val isForRows = cursor.isListening &&
                cursor.hasFocus == true &&
                rowStep(key, cursor.task, rows) != null
            if (isForRows && event.type == KeyEventType.KeyDown) {
                val step = cursor.press(key)
                val action = step?.action
                if (action != null) {
                    cheers?.prepareFor(action)
                    hasActed = action !is TaskAction.Open
                    onAction(action)
                } else if (step != null) {
                    scope.launch { list.reveal(rows, step.task) }
                }
            }
            isForRows
        }
        .onFocusChanged {
            cursor.release()
            cursor.hasFocus = it.isFocused
        }
        .focusRequester(focus)
        .focusable()
}

/** Where a task was when the cursor came to it. */
internal data class RowSpot(val task: TaskId, val index: Int, val place: Place) {
    /**
     * Stays with the task. When that is done or gone, it goes to the one that took its place. Among
     * the done tasks it is only when it was there before, or when nothing else is left.
     */
    fun after(rows: List<TaskRowState>): RowSpot? {
        val same = rows.spotOf(task)
        if (same?.place == place) return same
        val near = rows.filter { place == Place.DONE || !it.isDone }.ifEmpty { rows }
        return (near.getOrNull(index) ?: near.lastOrNull())?.let { rows.spotOf(it.id) }
    }
}

internal fun List<TaskRowState>.spotOf(task: TaskId): RowSpot? {
    val index = indexOfFirst { it.id == task }
    return getOrNull(index)?.let { RowSpot(task, index, it.place) }
}

private suspend fun LazyListState.reveal(rows: List<TaskRowState>, task: TaskId) {
    val places = rows.withIndex().associate { (index, row) -> row.id.value to index }
    val index = places[task.value] ?: return
    goNear(index, places)
    val row = layoutInfo.visibleItemsInfo.find { it.key == task.value } ?: return
    val end = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val hiddenBelow = row.offset + row.size - end
    val hiddenAbove = layoutInfo.viewportStartOffset - row.offset
    when {
        // What is above the rows comes along.
        index == 0 -> animateScrollToItem(0)
        hiddenBelow > 0 -> animateScrollBy(hiddenBelow.toFloat())
        hiddenAbove > 0 -> animateScrollBy(-hiddenAbove.toFloat())
    }
}

/**
 * Rows out of sight are not in the list yet, so the one at [index] is looked for on the way.
 *
 * @param places of all the rows, by their keys.
 */
private suspend fun LazyListState.goNear(index: Int, places: Map<String, Int>) {
    fun inSight() = layoutInfo.visibleItemsInfo.mapNotNull { places[it.key] }
    val page = layoutInfo.viewportSize.height / 2f
    var direction = Direction.DOWN
    while (index !in inSight()) {
        val known = directionTo(index, inSight())
        direction = known ?: direction
        val isAtTheEnd = scrollBy(if (direction == Direction.DOWN) page else -page) == 0f
        if (isAtTheEnd && (known != null || direction == Direction.UP)) return
        if (isAtTheEnd) direction = Direction.UP
    }
}
