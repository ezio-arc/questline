package io.github.ezio4518.questline.feature.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far a row has to go, as a part of its width. */
private const val FAR_ENOUGH = 0.35f

/** The part of the finger's way that a row follows on a side where nothing happens. */
private const val STIFF = 0.1f

private const val NOT_YET = 0.5f

@Stable
private class SwipeState(private val scope: CoroutineScope) {
    private var wayBack: Job? = null
    var width by mutableIntStateOf(0)
    var offset by mutableFloatStateOf(0f)
        private set

    val isFar: Boolean get() = width > 0 && abs(offset) > width * FAR_ENOUGH

    fun pull(delta: Float) {
        offset += delta
    }

    /** In the scope of the row, because the drag's own scope ends when a sheet opens above it. */
    fun comeBack() {
        wayBack = scope.launch { animate(offset, targetValue = 0f) { value, _ -> offset = value } }
    }

    /** A drag that the system takes away ends too, and nobody said yes to that one. */
    var isReleased = false

    fun hold() {
        wayBack?.cancel()
    }
}

/**
 * Pulls [content] to the left or the right. Far enough is a yes. The row always comes back by
 * itself, because the change can still need an answer or can fail.
 */
@Composable
internal fun SwipeRow(
    toRight: SwipeSide?,
    toLeft: SwipeSide?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val state = remember(scope) { SwipeState(scope) }
    fun sideAt(offset: Float) = if (offset > 0) toRight else toLeft
    // A pull changes the offset with each frame, and only these two draw something else.
    val direction by remember(state) { derivedStateOf { sign(state.offset) } }
    val isFar by remember(state) { derivedStateOf { state.isFar } }

    Box(
        modifier = modifier
            .onSizeChanged { state.width = it.width }
            .pointerInput(state) { watchRelease { state.isReleased = it } }
            .draggable(
                state = rememberDraggableState { delta ->
                    val wasFar = state.isFar
                    val canAct = sideAt(state.offset + delta) != null
                    state.pull(if (canAct) delta else delta * STIFF)
                    if (canAct && state.isFar && !wasFar) {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                },
                orientation = Orientation.Horizontal,
                enabled = toRight != null || toLeft != null,
                onDragStarted = { state.hold() },
                onDragStopped = {
                    if (state.isFar && state.isReleased) sideAt(state.offset)?.onSwipe?.invoke()
                    state.comeBack()
                }
            )
    ) {
        if (direction != 0f) {
            sideAt(direction)?.let { side ->
                Below(side, isRight = direction > 0, isFar, Modifier.matchParentSize())
            }
        }
        Box(Modifier.absoluteOffset { IntOffset(state.offset.roundToInt(), 0) }) { content() }
    }
}

/** Says false for a finger that comes down, and true for one that goes up by itself. */
private suspend fun PointerInputScope.watchRelease(onChange: (Boolean) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    onChange(false)
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        // The end of a gesture that was taken away comes as a used one.
        if (event.changes.any { it.changedToUp() }) onChange(true)
    } while (event.changes.any { it.pressed })
}

@Composable
private fun Below(
    side: SwipeSide,
    isRight: Boolean,
    isFar: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(side.background, MaterialTheme.shapes.small)
            .padding(horizontal = Spacing.l),
        contentAlignment =
            if (isRight) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
    ) {
        Icon(
            imageVector = side.icon,
            contentDescription = null,
            modifier = Modifier.alpha(if (isFar) 1f else NOT_YET),
            tint = side.tint
        )
    }
}
