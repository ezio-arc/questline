package io.github.ezio4518.questline.core.data

import kotlin.time.Instant
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * When one phone ended the series of this task, or null. The other phone can have finished the task
 * by then, which made its next repeat. What the last synced version says already is no news: the
 * user may have taken it back since.
 */
internal fun endOfSeries(base: JsonObject?, mine: JsonObject?, theirs: JsonObject): Instant? {
    val sides = listOfNotNull(mine, theirs)
    val left = sides.find { it.isLeftForGood && base?.isLeftForGood != true }
    val isFinished = sides.any { it.repeats && it.hasStatus(StoredStatus.DONE) }
    val single = sides.find { !it.repeats }
        ?.takeIf { isFinished && base != null && base.repeats && base.hasStatus(StoredStatus.OPEN) }
    return (left ?: single)?.instant(UPDATED_AT)
}

/** "Only this one" leaves the task open on its next day, so only "All of them" makes one of these. */
private val JsonObject.isLeftForGood: Boolean
    get() = repeats &&
        (hasStatus(StoredStatus.DROPPED) || (isDeleted && hasStatus(StoredStatus.OPEN)))

private val JsonObject.repeats: Boolean get() = (this[REPEAT_RULE] ?: JsonNull) != JsonNull

private const val REPEAT_RULE = "repeatRule"

/**
 * Puts right what two phones made of a task without knowing of each other. Each phone comes to the
 * same rows, times included, so they don't send them back and forth.
 */
internal class Repair(database: QuestlineDatabase) {
    private val sync = database.syncDao()
    private val tasks = database.taskDao()
    private val leftovers = database.repairDao()

    /** @param stopped the tasks whose series the user ended, and when. */
    suspend fun run(stopped: Map<String, Instant>) {
        val repeats = sync.tasks().filter { it.deletedAt == null && it.repeatOf != null }
            .groupBy { it.repeatOf }
        for (twins in repeats.values) deleteTwins(twins.filter { it.status == StoredStatus.OPEN })
        for ((id, at) in stopped) end(id, at, repeats)
        leftovers.deleteItemsOfDeletedTasks()
        leftovers.deleteDoubleRollovers()
    }

    /** An older app gives each repeat a random id, so two phones that finish one task make two. */
    private suspend fun deleteTwins(twins: List<TaskEntity>) {
        val at = twins.maxOfOrNull { it.updatedAt } ?: return
        twins.sortedWith(compareBy({ it.createdAt }, { it.id })).drop(1)
            .forEach { tasks.deleteTask(it.id, at) }
    }

    /** What is done stays. Only the open repeat at the end of the series goes. */
    private suspend fun end(id: String, at: Instant, repeats: Map<String?, List<TaskEntity>>) {
        for (next in repeats[id].orEmpty()) {
            if (next.status == StoredStatus.OPEN) tasks.deleteTask(next.id, at)
            end(next.id, at, repeats)
        }
    }
}
