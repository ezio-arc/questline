package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.moveTo
import io.github.ezio4518.questline.core.words.sendToVault
import kotlinx.datetime.LocalDate

/** What the user can do to a task in a list. One place carries all of them out, for every screen. */
@Immutable
sealed interface TaskAction {
    val id: TaskId

    /** Shows everything about the task. */
    data class Open(override val id: TaskId) : TaskAction

    data class ChangeDone(override val id: TaskId, val done: Boolean) : TaskAction

    /** @property toMain straight into the Main Quest of tomorrow. */
    data class Push(override val id: TaskId, val toMain: Boolean = false) : TaskAction

    data class PlanToday(override val id: TaskId) : TaskAction

    /** Opens the calendar to pick from. */
    data class PickDate(override val id: TaskId) : TaskAction

    data class PlanFor(override val id: TaskId, val date: LocalDate) : TaskAction

    data class SendToVault(override val id: TaskId) : TaskAction

    /**
     * The task lands below [below], or on top when that is null.
     *
     * @property step set for one step inside the same tier.
     */
    data class Move(
        override val id: TaskId,
        val tier: Tier,
        val below: TaskId? = null,
        val step: Direction? = null
    ) : TaskAction

    data class Duplicate(override val id: TaskId) : TaskAction

    data class Delete(override val id: TaskId) : TaskAction
}

enum class Direction { UP, DOWN }

/** Where a task is, which decides what can be done to it. */
enum class Place { TODAY, UPCOMING, VAULT, DONE }

/**
 * The menu of a task, from top to bottom.
 *
 * @param moves the steps inside its tier, for everybody who can't drag it.
 */
internal fun TaskRowState.menu(moves: List<TaskAction.Move> = emptyList()): List<TaskAction> =
    buildList {
        if (place == Place.TODAY) add(TaskAction.Push(id))
        if (place == Place.UPCOMING || place == Place.VAULT) add(TaskAction.PlanToday(id))
        if (place != Place.DONE) add(TaskAction.PickDate(id))
        if (place == Place.TODAY || place == Place.UPCOMING) add(TaskAction.SendToVault(id))
        addAll(moves)
        if (place == Place.TODAY || place == Place.UPCOMING) {
            Tier.entries.filter { it != tier }.forEach { add(TaskAction.Move(id, it)) }
        }
        add(TaskAction.Duplicate(id))
        add(TaskAction.Delete(id))
    }

internal val TaskRowState.swipeRight: TaskAction?
    get() = when (place) {
        Place.TODAY, Place.UPCOMING -> TaskAction.ChangeDone(id, true)
        Place.VAULT -> TaskAction.PlanToday(id)
        Place.DONE -> null
    }

internal val TaskRowState.swipeLeft: TaskAction?
    get() = TaskAction.Push(id).takeIf { place == Place.TODAY }

internal fun Words.label(action: TaskAction): String = when (action) {
    is TaskAction.Open -> openDetails
    is TaskAction.ChangeDone -> done
    is TaskAction.Push -> push
    is TaskAction.PlanToday -> doItToday
    is TaskAction.PickDate, is TaskAction.PlanFor -> pickDate
    is TaskAction.SendToVault -> sendToVault()
    is TaskAction.Move -> when (action.step) {
        null -> moveTo(action.tier)
        Direction.UP -> moveUp
        Direction.DOWN -> moveDown
    }

    is TaskAction.Duplicate -> duplicate
    is TaskAction.Delete -> delete
}
