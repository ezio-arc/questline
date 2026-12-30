package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.PushEventId
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/**
 * One step up the ladder. It changes the count and what follows from it, but not the day.
 *
 * | Push | What happens |
 * |---|---|
 * | 1 | Top of tomorrow, in the same tier |
 * | 2 | Top of tomorrow's Main Quest |
 * | 3 | Final Boss: the user has to decide |
 *
 * Bonus and repeating tasks never climb.
 */
internal fun Task.climbed(state: State, thresholds: Thresholds): Task = when {
    !canClimb -> this
    !state.settings.escalation ->
        copy(overdue = overdue || tier == Tier.MAIN, needsDecision = false)

    else -> {
        val count = (pushCount + 1).coerceAtMost(thresholds.finalBossAtPush)
        copy(
            pushCount = count,
            tier = if (count >= thresholds.promoteAtPush) Tier.MAIN else tier,
            overdue = overdue || tier == Tier.MAIN,
            needsDecision = count >= thresholds.finalBossAtPush
        )
    }
}

internal val Task.canClimb: Boolean
    get() = tier != Tier.BONUS && repeatRule == null

/** Whether a push makes [task] a Main Quest, or leaves it one, without being told to. */
fun pushLeadsToMain(task: Task, state: State, thresholds: Thresholds = Thresholds()): Boolean =
    task.climbed(state, thresholds).tier == Tier.MAIN

/** Only what climbs gets the Overdue tag that the question tells of. */
private val Task.needsConfirming: Boolean
    get() = tier == Tier.MAIN && canClimb

/** Whether a push needs an answer first, which only the app can ask for. */
internal fun Task.pushAsks(state: State, thresholds: Thresholds): Boolean =
    needsConfirming || climbed(state, thresholds).needsDecision

/** The user pushes [task] to tomorrow. It counts, also when the user makes it a Main Quest. */
internal fun push(
    task: Task,
    confirmed: Boolean,
    state: State,
    context: RuleContext,
    toMain: Boolean = false
): List<Effect> {
    val from = task.plannedDate?.takeIf { it <= context.now.today } ?: return emptyList()
    val climbed = task.climbed(state, context.thresholds)
    val to = context.now.tomorrow

    val line = AddPush(pushEvent(task, from, to, auto = false, context))
        .takeIf { task.canClimb && climbed.isNewStepAfter(task) }
    return when {
        climbed.needsDecision -> listOfNotNull(
            SaveTask(task.copy(pushCount = climbed.pushCount, needsDecision = true)),
            line,
            AskFinalBoss(task.id)
        )

        task.needsConfirming && !confirmed -> listOf(AskToConfirmPush(task.id))
        else -> listOfNotNull(SaveTask(climbed.pushedTo(to, toMain, state)), line)
    }
}

/** Another try at a push that is blocked is no new push. */
private fun Task.isNewStepAfter(before: Task): Boolean =
    !needsDecision || pushCount > before.pushCount

private fun Task.pushedTo(date: LocalDate, toMain: Boolean, state: State): Task {
    val decided = copy(untouchedDays = 0)
    return when {
        // The count that Bonus had frozen doesn't come back to life.
        toMain && tier == Tier.BONUS ->
            listOf(decided.copy(tier = Tier.MAIN, pushCount = 0)).placedOnTop(date, state)

        toMain -> listOf(decided.copy(tier = Tier.MAIN)).placedOnTop(date, state)
        canClimb -> listOf(decided).placedOnTop(date, state)
        else -> listOf(decided).placedAtBottom(date, state)
    }.single()
}

internal fun pushEvent(
    task: Task,
    from: LocalDate,
    to: LocalDate,
    auto: Boolean,
    context: RuleContext
) = PushEvent(PushEventId(context.newId()), task.id, context.now.instant, from, to, auto)
