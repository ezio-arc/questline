package io.github.ezio4518.questline.core.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskSource
import io.github.ezio4518.questline.core.model.Tier
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

// The tables, as in docs/db/erd.md. updatedAt and deletedAt are for the sync: a deleted row stays,
// marked, so that the other phones can hear about it. updatedAt is when the user changed the row, and
// not a rollover, or a phone that wakes up late would win over a decision on another one.
//
// The sync sends the first six as JSON. A new column needs a default there, because another phone
// can have an older version of the app.

/** Each of these is also what the server calls the rows, so it can never change. */
internal const val TASK = "task"
internal const val PUSH_EVENT = "push_event"
internal const val CHECKLIST_ITEM = "checklist_item"
internal const val DAY_STATE = "day_state"
internal const val DAY_RECORD = "day_record"
internal const val INBOX_ITEM = "inbox_item"

/**
 * @property placedAt when the user last chose the day and the place. A rollover and an edit leave it
 * as it is. Null in a row that no newer app has saved yet, and then [updatedAt] stands in for it.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@Entity(
    tableName = TASK,
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["repeatOf"],
            deferred = true
        )
    ],
    indices = [
        Index("closedAt", name = "idx_task_closed"),
        Index("repeatOf", name = "idx_task_repeat_of")
    ]
)
internal data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val tier: Tier,
    val rank: String,
    val plannedDate: LocalDate?,
    val dueDate: LocalDate?,
    val reminderTime: LocalTime?,
    val notes: String?,
    val estimateMin: Int?,
    val repeatRule: String?,
    val pushCount: Int,
    val needsDecision: Boolean,
    val overdue: Boolean,
    val untouchedDays: Int,
    val status: StoredStatus,
    val outcome: Outcome?,
    val closedAt: Instant?,
    val repeatOf: String?,
    val linkedEventId: String?,
    val source: TaskSource,
    val sourceId: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
    val area: Area? = null,
    // Left out while it is null, because a merge takes updatedAt only when it is not there.
    @EncodeDefault(EncodeDefault.Mode.NEVER) val placedAt: Instant? = null
)

internal enum class StoredStatus { OPEN, DONE, DROPPED }

@Serializable
@Entity(
    tableName = PUSH_EVENT,
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            deferred = true
        )
    ],
    indices = [Index("taskId", "at", name = "idx_pushevent_task_at")]
)
internal data class PushEventEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val at: Instant,
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val auto: Boolean,
    val updatedAt: Instant,
    val deletedAt: Instant? = null
)

@Serializable
@Entity(
    tableName = CHECKLIST_ITEM,
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            deferred = true
        )
    ],
    indices = [Index("taskId", "rank", name = "idx_checklist_task_rank")]
)
internal data class ChecklistItemEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val title: String,
    val rank: String,
    val done: Boolean,
    val updatedAt: Instant,
    val deletedAt: Instant? = null
)

/** One row at most, so its key never changes. A day that makes no sense is left out by the sync. */
@Serializable
@Entity(tableName = DAY_STATE)
internal data class DayStateEntity(
    val lastRolloverDate: LocalDate? = null,
    val lastActiveDate: LocalDate? = null,
    val lastSweepDate: LocalDate? = null,
    val lastLockInDate: LocalDate? = null,
    val lastWrapUpDate: LocalDate? = null,
    @Transient @PrimaryKey val id: Int = 0
)

@Serializable
@Entity(tableName = DAY_RECORD)
internal data class DayRecordEntity(
    @PrimaryKey val date: LocalDate,
    val mainTotal: Int,
    val mainDone: Int
)

/**
 * Something from another service that the user can make a task of.
 *
 * @property source text and not the enum, so that an older app can keep one of a service that it
 * doesn't know.
 * @property tags one in each line.
 * @property status the name of an [InboxStatus]. Text too, so that a new one doesn't stop the sync of
 * an older app, which then leaves the item alone.
 * @property taskId the task that the user made of it.
 */
@Serializable
@Entity(
    tableName = INBOX_ITEM,
    indices = [Index("status", "createdAt", name = "idx_inbox_status_created")]
)
internal data class InboxItemEntity(
    @PrimaryKey val id: String,
    val source: String,
    val account: String,
    val key: String,
    val title: String,
    val url: String,
    val tags: String,
    val createdAt: Instant,
    val status: String,
    val taskId: String?,
    val updatedAt: Instant
)

/** [GONE] is done over there, or not the user's any more. It can come back from that. */
internal enum class InboxStatus { OPEN, DISMISSED, GONE }

/** What the server has of a row, so that a difference is a change of the user. */
@Entity(tableName = "sync_base", primaryKeys = ["kind", "id"])
internal data class SyncBaseEntity(val kind: String, val id: String, val body: String)

/**
 * How far the sync is. One row at most, so its key never changes.
 *
 * @property userId the account that `sync_base` belongs to.
 * @property count names the count that [revision] belongs to. The server has a new one when it lost
 * its data. Null until it told us.
 */
@Entity(tableName = "sync_state")
internal data class SyncStateEntity(
    val userId: String,
    val revision: Long,
    val count: String? = null,
    @PrimaryKey val id: Int = 0
)
