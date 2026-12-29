package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

private val SECOND_TICK = 150.milliseconds

/** A task was finished. [isSweep] when it was the last one of the first tier. */
data class Cheer(val task: TaskId, val outcome: Outcome, val isSweep: Boolean = false)

/** Where the celebration starts, and what of it is on the screen. */
@Stable
internal class Cheers {
    internal val bursts = mutableStateListOf<Burst>()
    internal var isSweeping by mutableStateOf(false)

    private val checkboxes = mutableMapOf<TaskId, CheckboxSpot>()
    private val origins = mutableMapOf<TaskId, Offset>()

    fun add(task: TaskId, checkbox: CheckboxSpot) {
        checkboxes[task] = checkbox
    }

    fun remove(task: TaskId, checkbox: CheckboxSpot) {
        if (checkboxes[task] === checkbox) checkboxes -= task
    }

    /** To be called before [action] is carried out, because its row can be gone after that. */
    fun prepareFor(action: TaskAction) {
        if (action !is TaskAction.ChangeDone || !action.done) return
        checkboxes[action.id]?.center?.let { origins[action.id] = it }
    }

    fun show(cheer: Cheer) {
        bursts += Burst(origins.remove(cheer.task), cheer.outcome)
        if (cheer.isSweep) isSweeping = true
    }
}

/** Asked only at the moment of a tick, so a row that moves costs nothing more. */
internal class CheckboxSpot {
    var coordinates: LayoutCoordinates? = null

    val center: Offset?
        get() = coordinates?.takeIf { it.isAttached }?.let {
            it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
        }
}

/** Where the confetti for [task] starts, for as long as its row is there. */
@Composable
internal fun rememberCheckbox(task: TaskId): CheckboxSpot {
    val cheers = LocalCheers.current
    val checkbox = remember { CheckboxSpot() }
    DisposableEffect(cheers, task) {
        cheers?.add(task, checkbox)
        onDispose { cheers?.remove(task, checkbox) }
    }
    return checkbox
}

/** Whether the celebration of a won day covers the screen. */
@Composable
fun isCelebrating(): Boolean = LocalCheers.current?.isSweeping == true

internal val LocalCheers = staticCompositionLocalOf<Cheers?> { null }

/**
 * Celebrates finished tasks above [content]. With animations off on the phone, only the vibration
 * is left, and the texts on the screen say the rest.
 */
@Composable
fun CheerHost(cheers: Flow<Cheer>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { Cheers() }
    val haptics = LocalHapticFeedback.current
    var place by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(cheers, haptics) {
        cheers.collect {
            state.show(it)
            haptics.cheer(it)
        }
    }
    CompositionLocalProvider(LocalCheers provides state) {
        Box(modifier.onGloballyPositioned { place = it.positionInRoot() }) {
            content()
            for (burst in state.bursts) {
                key(burst) { Confetti(burst, place, onEnd = { state.bursts -= burst }) }
            }
            if (state.isSweeping) SweepMoment(onEnd = { state.isSweeping = false })
        }
    }
}

private suspend fun HapticFeedback.cheer(cheer: Cheer) {
    performHapticFeedback(HapticFeedbackType.Confirm)
    if (cheer.isSweep) {
        delay(SECOND_TICK)
        performHapticFeedback(HapticFeedbackType.LongPress)
    }
}
