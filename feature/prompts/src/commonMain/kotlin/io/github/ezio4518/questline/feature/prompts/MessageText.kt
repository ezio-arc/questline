package io.github.ezio4518.questline.feature.prompts

import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.CelebrateDone
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.after
import io.github.ezio4518.questline.core.rules.openToday
import io.github.ezio4518.questline.core.words.DetailsTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.addedTo
import io.github.ezio4518.questline.core.words.addedToVault
import io.github.ezio4518.questline.core.words.movedTo
import io.github.ezio4518.questline.core.words.placeText
import io.github.ezio4518.questline.core.words.wasMovedTo
import io.github.ezio4518.questline.core.words.wasPushed
import io.github.ezio4518.questline.core.words.wasSentToVault
import kotlinx.datetime.LocalDate

/** The words for [command], or null when the screen shows it already. */
internal fun Decision.textAfter(command: Command): ((Words) -> String)? = when (command) {
    is Command.Add -> textAfterAdd(command.task.plannedDate)
    is Command.Complete ->
        effects.firstNotNullOfOrNull { it as? CelebrateDone }?.let { done ->
            { if (isSweep) it.cleanSweep else it.win(done.outcome, done.doneToday) }
        }

    is Command.Push -> textAfterPush(command.id)
    is Command.Move -> textAfterMove(command)
    is Command.Edit -> textAfterEdit(command.id)
    is Command.PickDate -> { _ -> movedTo(command.date, today) }
    is Command.MoveAllToToday -> { _ -> movedTo(today, today) }
    else -> textAfterLeaving(command)
}

private fun textAfterLeaving(command: Command): ((Words) -> String)? = when (command) {
    is Command.SendToVault, is Command.SendAllToVault -> { words -> words.wasSentToVault() }
    is Command.LetGo -> { words -> words.wasLetGo }
    is Command.Delete -> { words -> words.wasDeleted }
    is Command.RemoveItem -> { words -> words.stepWasRemoved }
    is Command.Duplicate -> { words -> words.wasDuplicated }
    else -> null
}

private fun Decision.textAfterAdd(date: LocalDate?): (Words) -> String = when (date) {
    null -> { words -> words.addedToVault() }
    else -> { _ -> addedTo(date, today) }
}

/** A drag inside of a tier is on the screen already. Another tier can cost the count. */
private fun Decision.textAfterMove(command: Command.Move): ((Words) -> String)? {
    val old = before.tasks.find { it.id == command.id }
    return when {
        old == null -> null
        old.tier != command.tier -> { words -> words.wasMovedTo(command.tier) }
        command.isStep -> textAfterStep(command)
        else -> null
    }
}

/** A step without a drag can come from somebody who doesn't see the list. */
private fun Decision.textAfterStep(command: Command.Move): (Words) -> String {
    val row = before.after(effects).tasks.openToday(command.tier, today).map { it.id }
    return { _ -> placeText(row.indexOf(command.id) + 1, row.size) }
}

/** Only for an edit that loses something which the screen doesn't bring back. */
private fun Decision.textAfterEdit(id: TaskId): ((Words) -> String)? {
    val hadCount = before.tasks.any { it.id == id && it.pushCount > 0 }
    val hasNone = savedTask(id)?.pushCount == 0
    return if (hadCount && hasNone) { _ -> DetailsTexts.COUNT_IS_GONE } else null
}

private fun Decision.textAfterPush(id: TaskId): ((Words) -> String)? {
    val old = before.tasks.find { it.id == id }
    val new = savedTask(id)
    val date = new?.plannedDate
    return when {
        // The third push doesn't move the task. The Final Boss sheet opens instead.
        old == null || new == null || date == null || new.needsDecision -> null
        new.pushCount > old.pushCount -> { words ->
            words.wasPushed(new.pushCount, isPromoted = new.isPromotedFrom(old))
        }

        else -> { _ -> movedTo(date, today) }
    }
}
