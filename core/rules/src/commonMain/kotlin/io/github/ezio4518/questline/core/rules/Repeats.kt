package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.TaskId
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** The first day of this repeat that is [date] or later. */
fun RepeatRule.onOrAfter(date: LocalDate): LocalDate =
    generateSequence(date) { it.plus(1, DateTimeUnit.DAY) }.first { it.dayOfWeek in days }

/** The first day of this repeat that is later than [date]. */
fun RepeatRule.after(date: LocalDate): LocalDate = onOrAfter(date.plus(1, DateTimeUnit.DAY))

private const val ROUND = '~'
private const val SECOND = 2

/** Two devices that both finish a task offline make the same next one, and not one each. */
internal fun State.nextRound(id: TaskId, context: RuleContext): TaskId =
    TaskId(id.value.nextRound()).takeIf { find(it) == null } ?: TaskId(context.newId())

internal fun State.nextRound(id: ChecklistItemId, context: RuleContext): ChecklistItemId =
    ChecklistItemId(id.value.nextRound()).takeIf { new -> checklist.none { it.id == new } }
        ?: ChecklistItemId(context.newId())

/** `a`, `a~2`, `a~3`. The server takes no long ids, so it counts and doesn't grow each time. */
private fun String.nextRound(): String {
    val round = substringAfterLast(ROUND, missingDelimiterValue = "").toIntOrNull()
        ?: return "$this$ROUND$SECOND"
    return substringBeforeLast(ROUND) + ROUND + (round + 1)
}
