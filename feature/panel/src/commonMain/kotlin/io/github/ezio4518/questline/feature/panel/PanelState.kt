package io.github.ezio4518.questline.feature.panel

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.RowCursor
import io.github.ezio4518.questline.feature.today.AreaChoice
import io.github.ezio4518.questline.feature.today.TodayViewModel

private const val MOVE_MS = 250

/**
 * How far the panel is on the screen. It follows the finger, and goes the rest of the way by
 * itself.
 *
 * @param onOpen the finger let go and the panel stays.
 * @param onShownChange false once the panel is out of sight, so its window can go away.
 */
@Stable
class PanelState(private val onShownChange: (Boolean) -> Unit, private val onOpen: () -> Unit) {
    /** From 0 for closed to 1 for open. */
    var openness by mutableFloatStateOf(0f)
        private set

    /** Null while the finger decides. */
    internal var goal by mutableStateOf<Goal?>(null)
        private set

    /** Whether the panel has come all the way in and nobody closed it since. */
    internal var isIn by mutableStateOf(false)
        private set

    /** Goes up each time the panel is out of sight again. */
    internal var visits by mutableIntStateOf(0)
        private set

    /** Null while nobody adds a task. It is kept when the panel closes, so no typing is lost. */
    var draft by mutableStateOf<QuickAddInput?>(null)

    /** The filter of the day. Each visit starts with all tasks. */
    internal val areas = AreaChoice()

    /** The row that the keys are for. Each visit starts with a new one. */
    internal var cursor by mutableStateOf(RowCursor())
        private set

    val isOpen: Boolean get() = goal?.openness == 1f

    /** A new task starts in the area that the user looks at. */
    fun newDraft(filled: QuickAddInput = QuickAddInput()): QuickAddInput =
        filled.copy(area = filled.area ?: areas.area)

    /**
     * For letters that come before the text field is there.
     *
     * @return false for a space that starts no task, because that is a key of the rows.
     */
    fun type(text: String): Boolean {
        val before = draft
        if (text.isEmpty() || before == null && text.isBlank()) return false
        // The screen does this too, but the next space can be faster.
        cursor.pause()
        draft = (before ?: newDraft()).let { it.edited(it.text + text) }
        return true
    }

    fun pull(openness: Float) {
        onShownChange(true)
        isIn = false
        follow(openness)
    }

    /** The finger moves the open panel. [stay] or [close] says how that ends. */
    internal fun follow(openness: Float) {
        goal = null
        this.openness = openness.coerceIn(0f, 1f)
    }

    /** Back to where the panel was before the finger moved it. */
    internal fun stay() {
        goal = Goal(1f)
    }

    fun open() {
        onShownChange(true)
        goal = Goal(1f)
        onOpen()
    }

    fun close() {
        letGo()
        goal = Goal(0f)
    }

    /** Closes without a move, for a moment in which nothing is drawn. */
    fun hide() {
        letGo()
        follow(0f)
        leaveSight()
    }

    private fun letGo() {
        if (draft?.isBlank == true) draft = null
        isIn = false
    }

    private fun leaveSight() {
        visits++
        cursor = RowCursor()
        areas.area = null
        onShownChange(false)
    }

    internal suspend fun moveTo(goal: Goal) {
        animate(openness, goal.openness, animationSpec = tween(MOVE_MS)) { value, _ ->
            openness = value
        }
        if (goal.openness == 0f) leaveSight() else isIn = true
    }

    /** Not a data class: a second one with the same number starts a move of its own. */
    internal class Goal(val openness: Float)
}

/**
 * For Back and for a tap beside the form, which are easily an accident. Only an empty form goes
 * away. With something typed, the panel closes around it and [close] has to keep the draft.
 */
internal fun PanelState.leaveForm(close: () -> Unit) {
    if (draft?.isBlank == true) draft = null else close()
}

/** The form goes away at once. It comes back as it was when nothing could be saved. */
internal fun PanelState.add(typed: QuickAdd, today: TodayViewModel) {
    val form = draft
    draft = null
    areas.showsToo(typed)
    today.add(typed, onFail = { if (draft == null) draft = form })
}
