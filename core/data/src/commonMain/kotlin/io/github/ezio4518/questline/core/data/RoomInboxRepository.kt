package io.github.ezio4518.questline.core.data

import androidx.room3.withWriteTransaction
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.TaskId
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [InboxRepository] on the phone's own database. */
internal class RoomInboxRepository(private val database: QuestlineDatabase) : InboxRepository {
    private val dao = database.inboxDao()

    override val waiting: Flow<List<InboxItem>> =
        dao.waiting().map { items -> items.mapNotNull { it.toModel() } }

    override val changes: Flow<Unit> =
        database.invalidationTracker.createFlow("inbox_item").map {}

    override suspend fun followed(source: InboxSource, account: String): List<FollowedItem> =
        dao.followed(source.name, account).mapNotNull { stored ->
            stored.toModel()?.let { FollowedItem(it, stored.taskId?.let(::TaskId)) }
        }

    override suspend fun found(items: List<InboxItem>, at: Instant) =
        database.withWriteTransaction {
            for (item in items) {
                val old = dao.item(item.id.value)
                val isBack = old == null || old.status == InboxStatus.GONE
                val new = item.toEntity(
                    status = if (isBack) InboxStatus.OPEN else old.status,
                    // Back while its task is still open, it is that task. After that, it is new work.
                    taskId = old?.taskId?.takeIf { !isBack || isOpenTask(it) },
                    // The same time as before, or each look would be a change for the sync.
                    updatedAt = old?.updatedAt ?: at
                )
                if (new != old) dao.save(new.copy(updatedAt = at))
            }
        }

    private suspend fun isOpenTask(id: String): Boolean = database.taskDao().anyTask(id)
        .let { it != null && it.deletedAt == null && it.status == StoredStatus.OPEN }

    override suspend fun taken(id: InboxItemId, taskId: TaskId, at: Instant) =
        change(id, at) { it.copy(status = InboxStatus.OPEN, taskId = taskId.value) }

    override suspend fun dismiss(id: InboxItemId, at: Instant) =
        change(id, at) { it.copy(status = InboxStatus.DISMISSED) }

    override suspend fun restore(id: InboxItemId, at: Instant) = change(id, at) {
        if (it.status == InboxStatus.DISMISSED) it.copy(status = InboxStatus.OPEN) else it
    }

    override suspend fun left(ids: List<InboxItemId>, at: Instant) = ids.forEach { id ->
        change(id, at) {
            it.copy(status = InboxStatus.GONE, title = "", url = "", tags = "")
        }
    }

    private suspend fun change(
        id: InboxItemId,
        at: Instant,
        change: (InboxItemEntity) -> InboxItemEntity
    ) = database.withWriteTransaction {
        val old = dao.item(id.value)
        val new = old?.let(change)
        if (new != null && new != old) dao.save(new.copy(updatedAt = at))
    }
}

private const val BETWEEN_TAGS = "\n"

/** Null for a service that only a newer app knows. */
private fun InboxItemEntity.toModel(): InboxItem? =
    InboxSource.entries.find { it.name == source }?.let {
        InboxItem(
            id = InboxItemId(id),
            source = it,
            account = account,
            key = key,
            title = title,
            url = url,
            tags = tags.split(BETWEEN_TAGS).filter(String::isNotEmpty),
            createdAt = createdAt
        )
    }

private fun InboxItem.toEntity(status: InboxStatus, taskId: String?, updatedAt: Instant) =
    InboxItemEntity(
        id = id.value,
        source = source.name,
        account = account,
        key = key,
        title = title,
        url = url,
        tags = tags.take(InboxItem.MAX_TAGS).joinToString(BETWEEN_TAGS) {
            it.replace(BETWEEN_TAGS, " ")
        },
        // As the table keeps it, or a finer one would look new each time.
        createdAt = Instant.fromEpochMilliseconds(createdAt.toEpochMilliseconds()),
        status = status,
        taskId = taskId,
        updatedAt = updatedAt
    )
