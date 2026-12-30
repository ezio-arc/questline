package io.github.ezio4518.questline.feature.prompts

import androidx.lifecycle.SavedStateHandle
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.AskToConfirmPush
import io.github.ezio4518.questline.core.rules.AskWhichOnes
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Occurrences

internal const val OPEN = "open"
internal const val PICKING = "picking"
internal const val CONFIRMING = "confirming"
internal const val LEAVING = "leaving"

/** Opens the questions of [decision], and closes the details of a task that it took away. */
internal fun SavedStateHandle.follow(decision: Decision) {
    decision.effects.firstNotNullOfOrNull { it as? AskToConfirmPush }
        ?.let { set(CONFIRMING, it.id.value) }
    decision.askedWhich()?.let { set(LEAVING, it) }
    // The task itself moves on to its next day, so its details would stay open.
    if (decision.skipped()?.value == get<String>(OPEN)) set<String?>(OPEN, null)
}

/** One text for the saved state, such as `DELETE gym`. */
private fun Decision.askedWhich(): String? {
    val asked = effects.firstNotNullOfOrNull { it as? AskWhichOnes }?.ids?.firstOrNull()
    val wayOut = when (command) {
        is Command.SendToVault -> WayOut.VAULT
        is Command.LetGo -> WayOut.LET_GO
        is Command.Delete -> WayOut.DELETE
        else -> null
    }
    return if (asked == null || wayOut == null) null else "$wayOut ${asked.value}"
}

/** A finished task is on the screen too, and can only be deleted. */
internal fun Snapshot.whichOnes(asked: String?): Prompt? {
    val wayOut = WayOut.entries.find { it.name == asked?.substringBefore(' ') } ?: return null
    val task = state.tasks.find { it.id.value == asked?.substringAfter(' ') }
        ?.takeIf { it.repeatRule != null }
        ?.takeIf { it.status == TaskStatus.Open || wayOut == WayOut.DELETE }
    return task?.let { Prompt.WhichOnes(it.id, it.title, wayOut) }
}

/** The repeating task of which only this one was deleted or let go. */
private fun Decision.skipped(): TaskId? = when (val command = command) {
    is Command.LetGo -> command.id.takeIf { command.which == Occurrences.ONLY_THIS }
    is Command.Delete -> command.id.takeIf { command.which == Occurrences.ONLY_THIS }
    else -> null
}
