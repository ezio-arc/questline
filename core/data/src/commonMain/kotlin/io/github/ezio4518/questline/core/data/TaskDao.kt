package io.github.ezio4518.questline.core.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/** No title is blank, not even this one. */
internal const val DELETED_TITLE = "Deleted"

/** An open task has no `closedAt`. */
internal const val IN_USE = "deletedAt IS NULL AND (closedAt IS NULL OR closedAt >= :since)"

/**
 * Tasks and what belongs to them. A deleted row stays for the sync, but not what the user wrote in it.
 *
 * REPLACE deletes the old row and adds the new one. That is safe only while no foreign key cascades,
 * or saving a task would delete its checklist. It also moves the row to the end of the table, so a
 * list needs an ORDER BY to stay the same.
 */
@Dao
internal interface TaskDao {
    /** The open ones, and those closed [since] then. */
    @Query("SELECT * FROM task WHERE $IN_USE ORDER BY createdAt, id")
    suspend fun tasksInUse(since: Instant): List<TaskEntity>

    /** Finds a deleted one too. */
    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun anyTask(id: String): TaskEntity?

    @Query("SELECT * FROM checklist_item WHERE id = :id")
    suspend fun anyItem(id: String): ChecklistItemEntity?

    /** The items of [tasksInUse]. */
    @Query(
        "SELECT * FROM checklist_item WHERE deletedAt IS NULL " +
            "AND taskId IN (SELECT id FROM task WHERE $IN_USE) ORDER BY taskId, rank, id"
    )
    suspend fun checklistInUse(since: Instant): List<ChecklistItemEntity>

    @Query("SELECT * FROM push_event WHERE taskId = :taskId AND deletedAt IS NULL ORDER BY at")
    fun pushHistory(taskId: String): Flow<List<PushEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(push: PushEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: ChecklistItemEntity)

    @Query(
        "UPDATE task SET title = '$DELETED_TITLE', notes = NULL, deletedAt = :at, " +
            "updatedAt = :at WHERE id = :id"
    )
    suspend fun deleteTask(id: String, at: Instant)

    @Query("UPDATE push_event SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun deletePush(id: String, at: Instant)

    @Query(
        "UPDATE checklist_item SET title = '$DELETED_TITLE', deletedAt = :at, updatedAt = :at " +
            "WHERE id = :id"
    )
    suspend fun deleteItem(id: String, at: Instant)
}
