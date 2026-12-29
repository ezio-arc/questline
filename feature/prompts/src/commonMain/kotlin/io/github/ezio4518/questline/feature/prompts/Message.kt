package io.github.ezio4518.questline.feature.prompts

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.CelebrateCleanSweep
import io.github.ezio4518.questline.core.rules.CelebrateDone
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Effect
import io.github.ezio4518.questline.core.rules.Refuse
import io.github.ezio4518.questline.core.rules.SaveTask
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.refusal
import io.github.ezio4518.questline.core.words.wasPushedAloud
import io.github.ezio4518.questline.feature.components.Cheer

/**
 * One line at the bottom of the screen.
 *
 * @property undo what the Undo button takes back, or null without one.
 * @property finished the title of the task when this celebrates one, or null.
 * @property aloud what TalkBack says in place of [text], or null for the same.
 */
@Immutable
class Message(
    val undo: Decision?,
    val finished: String? = null,
    val aloud: ((Words) -> String)? = null,
    val text: (Words) -> String
)

/** What to say about a decision. Null when the screen shows it already, or nothing changed. */
internal fun Decision.message(): Message? {
    val refused = effects.firstNotNullOfOrNull { it as? Refuse }
    return when {
        refused != null -> Message(undo = null) { it.refusal(refused.reason) }
        effects.none { it is Effect.Change } -> null
        else -> textAfter(command)?.let {
            Message(undo = this, finishedTitle(), aloudAfter(command), it)
        }
    }
}

/** What the screen celebrates, or null. */
internal fun Decision.cheer(): Cheer? =
    effects.firstNotNullOfOrNull { it as? CelebrateDone }?.let { done ->
        Cheer(done.id, done.outcome, isSweep)
    }

internal val Decision.isSweep: Boolean get() = effects.any { it is CelebrateCleanSweep }

private fun Decision.finishedTitle(): String? =
    effects.firstNotNullOfOrNull { it as? CelebrateDone }?.let { done ->
        before.tasks.find { it.id == done.id }?.title
    }

private fun Decision.aloudAfter(command: Command): ((Words) -> String)? {
    val id = (command as? Command.Push)?.id
    val old = before.tasks.find { it.id == id }
    val new = id?.let(::savedTask)
    if (old == null || new == null || new.pushCount == old.pushCount) return null
    return { words -> words.wasPushedAloud(new.pushCount, new.isPromotedFrom(old)) }
}

internal fun Decision.savedTask(id: TaskId): Task? =
    effects.firstNotNullOfOrNull { (it as? SaveTask)?.task?.takeIf { it.id == id } }

internal fun Task.isPromotedFrom(old: Task) = tier == Tier.MAIN && old.tier != Tier.MAIN
