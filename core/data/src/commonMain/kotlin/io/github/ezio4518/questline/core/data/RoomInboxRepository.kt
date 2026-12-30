package io.github.ezio4518.questline.core.data

import androidx.room3.withWriteTransaction
import io.github.ezio4518.questline.core.connect.OldNames
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.readable
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [InboxRepository] on the phone's own database. */
internal class RoomInboxRepository(private val database: QuestlineDatabase) : InboxRepository {
    private val dao = database.inboxDao()

    override val waiting: Flow<List<InboxItem>> =
        dao.waiting().map { items -> items.mapNotNull { it.toModel() } }

    override val changes: Flow<Unit> =
        database.invalidationTracker.createFlow(INBOX_ITEM).map {}

    override suspend fun followed(source: InboxSource, account: String): List<FollowedItem> =
        dao.followed(source.name, account).mapNotNull { stored ->
            stored.toModel()?.let { FollowedItem(it, stored.taskId?.let(::TaskId)) }
        }

    override suspend fun found(items: List<InboxItem>, at: Instant) =
        database.withWriteTransaction {
            for (item in items) {
                val old = dao.item(item.id.value)
                val isBack = old == null || old.status == InboxStatus.GONE.name
                val seen = if (isBack) item else item.copy(createdAt = old.createdAt)
                val new = seen.toEntity(
                    status = if (isBack) InboxStatus.OPEN.name else old.status,
                    // Back while its task is still open, it is that task. After that, it is new work.
                    taskId = old?.taskId?.takeIf { !isBack || isOpenTask(it) },
                    // The same time as before, or each look would be a change for the sync.
                    updatedAt = old?.updatedAt ?: at
                )
                if (new != old) dao.save(new.copy(updatedAt = at))
            }
        }

    override suspend fun renamed(source: InboxSource, old: OldNames, account: String, at: Instant) =
        database.withWriteTransaction {
            for (row in dao.ofAccount(source.name, old.account)) {
                val id = old.newId(InboxItemId(row.id)).value
                val known = dao.item(id)
                val renamed = row.copy(id = id, account = account, updatedAt = at)
                val isGone = row.status == InboxStatus.GONE.name
                when {
                    known == null -> dao.save(renamed)
                    !isGone -> dao.save(renamed.joinedWith(known))
                }
                if (!isGone) dao.save(row.gone().copy(updatedAt = at))
            }
        }

    private suspend fun isOpenTask(id: String): Boolean = database.taskDao().anyTask(id)
        .let { it != null && it.deletedAt == null && it.status == StoredStatus.OPEN }

    override suspend fun taken(id: InboxItemId, taskId: TaskId, at: Instant) =
        change(id, at) { it.copy(status = InboxStatus.OPEN.name, taskId = taskId.value) }

    override suspend fun dismiss(id: InboxItemId, at: Instant) =
        change(id, at) { it.copy(status = InboxStatus.DISMISSED.name) }

    override suspend fun restore(id: InboxItemId, at: Instant) = change(id, at) {
        val isDismissed = it.status == InboxStatus.DISMISSED.name
        if (isDismissed) it.copy(status = InboxStatus.OPEN.name) else it
    }

    override suspend fun left(ids: List<InboxItemId>, at: Instant) =
        ids.forEach { id -> change(id, at) { it.gone() } }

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

private fun InboxItemEntity.gone() =
    copy(status = InboxStatus.GONE.name, title = "", url = "", tags = "")

/** One item that was saved under two names. What the user did with either of them counts. */
private fun InboxItemEntity.joinedWith(known: InboxItemEntity): InboxItemEntity = when {
    known.status == InboxStatus.GONE.name -> copy(taskId = taskId ?: known.taskId)
    known.status == InboxStatus.OPEN.name -> known.copy(
        status = status,
        taskId = known.taskId ?: taskId,
        updatedAt = updatedAt
    )

    else -> known.copy(taskId = known.taskId ?: taskId, updatedAt = updatedAt)
}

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

private fun InboxItem.toEntity(status: String, taskId: String?, updatedAt: Instant) =
    InboxItemEntity(
        id = id.value,
        source = source.name,
        account = account,
        key = key.readable(),
        title = title.readable(),
        url = url.readable(),
        tags = tags.take(InboxItem.MAX_TAGS).joinToString(BETWEEN_TAGS) {
            it.readable().replace(BETWEEN_TAGS, " ")
        },
        // As the table keeps it, or a finer one would look new each time.
        createdAt = Instant.fromEpochMilliseconds(createdAt.toEpochMilliseconds()),
        status = status,
        taskId = taskId,
        updatedAt = updatedAt
    )
