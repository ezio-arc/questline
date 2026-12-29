package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek

internal fun Task.toEntity(now: Instant): TaskEntity {
    val done = status as? TaskStatus.Done
    return TaskEntity(
        id = id.value,
        title = title,
        tier = tier,
        rank = rank.value,
        plannedDate = plannedDate,
        dueDate = dueDate,
        reminderTime = reminderTime,
        notes = notes,
        estimateMin = estimateMin,
        repeatRule = repeatRule?.toText(),
        pushCount = pushCount,
        needsDecision = needsDecision,
        overdue = overdue,
        untouchedDays = untouchedDays,
        status = when (status) {
            TaskStatus.Open -> StoredStatus.OPEN
            is TaskStatus.Done -> StoredStatus.DONE
            is TaskStatus.Dropped -> StoredStatus.DROPPED
        },
        outcome = done?.outcome,
        closedAt = done?.at ?: (status as? TaskStatus.Dropped)?.at,
        repeatOf = repeatOf?.value,
        linkedEventId = linkedEventId?.value,
        source = source,
        sourceId = sourceId,
        createdAt = createdAt,
        updatedAt = now,
        area = area
    )
}

/** @throws IllegalStateException with the id of a row that breaks a rule of [Task]. */
internal fun TaskEntity.toModel(): Task = try {
    toTask()
} catch (e: IllegalArgumentException) {
    throw IllegalStateException("Task $id can't be read", e)
}

private fun TaskEntity.toTask() = Task(
    id = TaskId(id),
    title = title,
    tier = tier,
    rank = Rank(rank),
    createdAt = createdAt,
    plannedDate = plannedDate,
    dueDate = dueDate,
    reminderTime = reminderTime,
    notes = notes,
    estimateMin = estimateMin,
    repeatRule = repeatRule?.toRepeatRule(),
    pushCount = pushCount,
    status = when (status) {
        StoredStatus.OPEN -> TaskStatus.Open
        StoredStatus.DONE -> TaskStatus.Done(checkNotNull(closedAt), checkNotNull(outcome))
        StoredStatus.DROPPED -> TaskStatus.Dropped(checkNotNull(closedAt))
    },
    linkedEventId = linkedEventId?.let(::EventId),
    source = source,
    sourceId = sourceId,
    needsDecision = needsDecision,
    overdue = overdue,
    untouchedDays = untouchedDays,
    repeatOf = repeatOf?.let(::TaskId),
    area = area
)

/**
 * Puts the times on a row that is about to replace [old].
 *
 * A rollover is no change by the user, so the row keeps the time of the last one. What the user does
 * to the text of a task says nothing about its place.
 */
internal fun TaskEntity.stamped(old: TaskEntity?, isByUser: Boolean): TaskEntity {
    if (old == null) return copy(placedAt = updatedAt)
    val isPlaced = isByUser && place != old.place
    return copy(
        updatedAt = if (isByUser) updatedAt else old.updatedAt,
        placedAt = if (isPlaced) updatedAt else old.placedAt ?: old.updatedAt
    )
}

/** Without the untouched days, because every edit sets them back. */
private val TaskEntity.place: List<Any?>
    get() = listOf(plannedDate, tier, rank, pushCount, needsDecision, overdue)

private fun RepeatRule.toText(): String = days.sorted().joinToString(",") { it.name }

private fun String.toRepeatRule() = RepeatRule(split(",").map(DayOfWeek::valueOf).toSet())
