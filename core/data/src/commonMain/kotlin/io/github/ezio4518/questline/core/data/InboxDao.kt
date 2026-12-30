package io.github.ezio4518.questline.core.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface InboxDao {
    /** An item whose task was deleted waits again, so that Undo of the task brings it back. */
    @Query(
        "SELECT * FROM inbox_item WHERE status = 'OPEN' AND NOT EXISTS " +
            "(SELECT 1 FROM task WHERE task.id = inbox_item.taskId AND task.deletedAt IS NULL) " +
            "ORDER BY createdAt DESC"
    )
    fun waiting(): Flow<List<InboxItemEntity>>

    /** All that can still be open over there. */
    @Query(
        "SELECT * FROM inbox_item WHERE status IN ('OPEN', 'DISMISSED') AND account = :account " +
            "AND source = :source"
    )
    suspend fun followed(source: String, account: String): List<InboxItemEntity>

    @Query("SELECT * FROM inbox_item WHERE account = :account AND source = :source")
    suspend fun ofAccount(source: String, account: String): List<InboxItemEntity>

    @Query("SELECT * FROM inbox_item WHERE id = :id")
    suspend fun item(id: String): InboxItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: InboxItemEntity)
}
