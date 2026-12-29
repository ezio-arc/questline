package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.AddPush
import io.github.ezio4518.questline.core.rules.CelebrateCleanSweep
import io.github.ezio4518.questline.core.rules.CelebrateDone
import io.github.ezio4518.questline.core.rules.CloseDay
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.SaveTask

/** Pushes that nobody made, but the end of the day did. */
private enum class NoSurface { ROLLOVER }

private enum class Choice { TODAY, DATE, VAULT, DROP }

/** What happened in this decision. Nothing did when the rules refused it or only asked back. */
internal fun Decision.events(surface: Surface): List<AnalyticsEvent> {
    val ofRitual = (command as? Command.FinishRitual)?.takeIf { effects.isNotEmpty() }?.event()
    val ofCommand = (command as? Command.ByUser)?.let { event(it, surface) }
    val ofEffects = effects.mapNotNull { effect ->
        when (effect) {
            is CelebrateDone -> AnalyticsEvent(EventName.TASK_COMPLETED) {
                val task = taskBefore(effect.id)
                put(Property.SURFACE, surface)
                put(Property.OUTCOME, effect.outcome)
                if (task != null) {
                    put(Property.TIER, task.tier)
                    put(Property.PUSH_COUNT, task.pushCount)
                }
            }

            is CelebrateCleanSweep -> AnalyticsEvent(EventName.CLEAN_SWEEP) {
                put(Property.MAIN_COUNT, effect.mainCount)
            }

            is CloseDay -> AnalyticsEvent(EventName.DAY_CLOSED) {
                put(Property.MAIN_TOTAL, effect.record.mainTotal)
                put(Property.MAIN_DONE, effect.record.mainDone)
            }

            else -> null
        }
    }
    return listOfNotNull(ofCommand, ofRitual) + pushes(surface) + ofEffects
}

private fun Decision.event(command: Command.ByUser, surface: Surface): AnalyticsEvent? {
    val saved = effects.firstNotNullOfOrNull { it as? SaveTask }?.task ?: return null
    return when (command) {
        is Command.Add -> created(saved, command.task.tokenCount, surface)
        is Command.Duplicate -> created(saved, tokenCount = null, surface)

        is Command.Move -> AnalyticsEvent(EventName.TASK_REORDERED) {
            put(Property.SURFACE, surface)
            put(Property.CROSSED_DIVIDER, saved.tier != taskBefore(saved.id)?.tier)
        }

        is Command.DoItToday -> finalBoss(command.id, Choice.TODAY)
        is Command.PickDate -> finalBoss(command.id, Choice.DATE)
        is Command.SendToVault -> finalBoss(command.id, Choice.VAULT)
        is Command.LetGo -> finalBoss(command.id, Choice.DROP)
        else -> null
    }
}

private fun created(task: Task, tokenCount: Int?, surface: Surface) =
    AnalyticsEvent(EventName.TASK_CREATED) {
        put(Property.SURFACE, surface)
        put(Property.TIER, task.tier)
        tokenCount?.let { put(Property.PARSED_TOKENS_COUNT, it) }
    }

private fun Command.FinishRitual.event() = AnalyticsEvent(EventName.RITUAL_COMPLETED) {
    put(Property.RITUAL, ritual)
    put(Property.DURATION_S, seconds)
}

private fun Decision.finalBoss(id: TaskId, choice: Choice): AnalyticsEvent? =
    if (taskBefore(id)?.needsDecision == true) {
        AnalyticsEvent(EventName.FINAL_BOSS_RESOLVED) { put(Property.CHOICE, choice) }
    } else {
        null
    }

/**
 * When the user pushes for the third time, the task stays where it is and gets no line in the
 * history, but the ghost rate counts that push too. A task that comes to Final Boss again after "Do
 * it today" is still on its third one.
 */
private fun Decision.pushes(surface: Surface): List<AnalyticsEvent> {
    val inHistory = effects.mapNotNull { (it as? AddPush)?.push?.taskId }.toSet()
    val pushed = (command as? Command.Push)?.id
    return effects.filterIsInstance<SaveTask>().mapNotNull { (task) ->
        val before = taskBefore(task.id)
        val isPushed = task.id in inHistory || task.id == pushed
        if (before == null || !isPushed || before.isAtFinalBoss(task)) return@mapNotNull null
        pushEvent(before, task, surface)
    }
}

private fun Task.isAtFinalBoss(after: Task): Boolean =
    needsDecision || after.needsDecision && after.pushCount == pushCount

private fun Decision.pushEvent(before: Task, after: Task, surface: Surface) =
    AnalyticsEvent(EventName.TASK_PUSHED) {
        put(Property.SURFACE, if (command is Command.ByUser) surface else NoSurface.ROLLOVER)
        put(Property.TIER, before.tier)
        put(Property.PUSH_COUNT_AFTER, after.pushCount)
    }

private fun Decision.taskBefore(id: TaskId): Task? = before.tasks.find { it.id == id }
