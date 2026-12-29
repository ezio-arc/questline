package io.github.ezio4518.questline.core.data

import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject

/** One phone deleted this open task while the other one finished it, which made its next repeat. */
internal fun JsonObject.isFinishedAndStopped(mine: JsonObject?, theirs: JsonObject): Boolean =
    hasStatus(StoredStatus.DONE) &&
        listOfNotNull(mine, theirs).any { it.isDeleted && it.hasStatus(StoredStatus.OPEN) }

/**
 * Puts right what two phones made of a task without knowing of each other. Each phone comes to the
 * same rows, times included, so they don't send them back and forth.
 */
internal class Repair(database: QuestlineDatabase) {
    private val sync = database.syncDao()
    private val tasks = database.taskDao()
    private val leftovers = database.repairDao()

    /** @param stopped the tasks whose series the user ended by deleting them. */
    suspend fun run(stopped: Set<String>) {
        val repeats = sync.tasks().filter { it.deletedAt == null && it.repeatOf != null }
            .groupBy { it.repeatOf }
        for (twins in repeats.values) deleteTwins(twins.filter { it.status == StoredStatus.OPEN })
        for (task in stopped.mapNotNull { tasks.anyTask(it) }) {
            task.deletedAt?.let { end(task.id, it, repeats) }
        }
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
