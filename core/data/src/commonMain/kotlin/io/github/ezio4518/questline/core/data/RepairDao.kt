package io.github.ezio4518.questline.core.data

import androidx.room3.Dao
import androidx.room3.Query

/** Removes what is left over when two phones changed the same things. */
@Dao
internal interface RepairDao {
    /** Both phones rolled a task over on the same day. The line that the server has stays. */
    @Query(
        "DELETE FROM push_event WHERE auto = 1 AND id NOT IN ($KNOWN) AND EXISTS " +
            "(SELECT 1 FROM push_event AS other WHERE other.taskId = push_event.taskId " +
            "AND other.fromDate = push_event.fromDate AND other.toDate = push_event.toDate " +
            "AND other.auto = 1 AND other.id IN ($KNOWN))"
    )
    suspend fun deleteDoubleRollovers()

    /** One phone can add an item to a task that another one deletes. */
    @Query(
        "UPDATE checklist_item SET title = '$DELETED_TITLE', " +
            "deletedAt = (SELECT deletedAt FROM task WHERE task.id = taskId), " +
            "updatedAt = (SELECT deletedAt FROM task WHERE task.id = taskId) " +
            "WHERE deletedAt IS NULL " +
            "AND taskId IN (SELECT id FROM task WHERE deletedAt IS NOT NULL)"
    )
    suspend fun deleteItemsOfDeletedTasks()
}
