package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.ezio4518.questline.core.model.TaskId
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Longer than saving takes. */
internal const val SAVED_BY_NOW_MS = 1_000L

/** The order that the finger makes, and the list that it is made in. */
@Stable
class SectionDrag<K> internal constructor(
    sections: List<Section<K>>,
    inHand: MutableState<TaskId?>
) {
    internal var sections by mutableStateOf(sections)
    internal var isWaiting by mutableStateOf(false)
    internal var lifted by inHand
    private val saved = sections

    /** The section that the lifted row would go to, or null while that is its own one. */
    internal val landing: K? by derivedStateOf {
        val key = lifted?.value
        val spot = key?.let { this.sections.spotOf(it) }
        spot?.key.takeIf { it != key?.let(saved::spotOf)?.key }
    }

    /**
     * These keep the room of their empty text during a drag, and no other section gets one. The list
     * would move below the finger otherwise, and the task would jump to and fro at the heading.
     */
    internal val emptyAtFirst = sections.filter { it.tasks.isEmpty() }.map { it.key }.toSet()
    internal lateinit var lazyList: ReorderableLazyListState
    internal lateinit var onDropped: (TaskId) -> Unit

    /** Whether no task is in the section [key], where the finger holds one now too. */
    fun isEmpty(key: K): Boolean = sections.first { it.key == key }.tasks.isEmpty()
}

/**
 * Lets the user drag tasks inside a section and to another one.
 *
 * The rows stay where the finger left them until the new [sections] arrive. If none do, because
 * nothing could be saved, they go back. Sections that arrive while the finger holds a task wait until
 * it lets go.
 *
 * @param keepsOrder false when only the section of a task is saved, and not its place in there.
 * @param onDrop gets the task, its new section and the task above it. False means that nothing
 * will change.
 */
@Composable
fun <K> rememberSectionDrag(
    sections: List<Section<K>>,
    listState: LazyListState = rememberLazyListState(),
    keepsOrder: Boolean = true,
    onDrop: (TaskRowState, K, TaskRowState?) -> Boolean
): SectionDrag<K> {
    val haptics = LocalHapticFeedback.current
    val latestOnDrop by rememberUpdatedState(onDrop)
    val lifted = remember { mutableStateOf<TaskId?>(null) }
    val shown = sections.heldWhile(lifted.value)
    val drag = remember(shown) { SectionDrag(shown, lifted) }
    drag.lazyList = rememberReorderableLazyListState(listState) { from, to ->
        val moved = drag.sections.moved(from.key, to.key)
        drag.sections.tickFor(from.key, moved, keepsOrder)?.let(haptics::performHapticFeedback)
        drag.sections = moved
    }
    drag.onDropped = { id ->
        val key = id.value
        drag.lifted = null
        val task = shown.flatMap { it.tasks }.find { it.id == id }
        val spot = drag.sections.spotOf(key)
        val changes = task != null &&
            spot != null &&
            spot != shown.spotOf(key) &&
            latestOnDrop(task, spot.key, spot.below)
        if (changes) drag.isWaiting = true else drag.sections = shown
    }
    if (drag.isWaiting) {
        LaunchedEffect(drag) {
            delay(SAVED_BY_NOW_MS)
            drag.isWaiting = false
            drag.sections = shown
        }
    }
    return drag
}

/**
 * The sections from before the finger took the task [lifted]. A sync can bring new ones at any
 * moment, and the task would jump back out of the hand.
 */
@Composable
private fun <K> List<Section<K>>.heldWhile(lifted: TaskId?): List<Section<K>> {
    var held by remember { mutableStateOf(this) }
    val isStillThere = lifted != null && spotOf(lifted.value) != null
    if (!isStillThere) held = this
    return held
}

/**
 * What the hand feels when the order becomes [moved]: a light tick, or a clear one for a new section.
 * No light one without [keepsOrder], because it would promise that the new place stays.
 */
internal fun <K> List<Section<K>>.tickFor(
    taskKey: Any,
    moved: List<Section<K>>,
    keepsOrder: Boolean = true
): HapticFeedbackType? = when {
    moved == this -> null
    moved.spotOf(taskKey)?.key != spotOf(taskKey)?.key -> HapticFeedbackType.SegmentTick
    keepsOrder -> HapticFeedbackType.SegmentFrequentTick
    else -> null
}
