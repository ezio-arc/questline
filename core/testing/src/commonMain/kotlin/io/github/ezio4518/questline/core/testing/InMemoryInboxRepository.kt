package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.connect.OldNames
import io.github.ezio4518.questline.core.data.FollowedItem
import io.github.ezio4518.questline.core.data.InboxRepository
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.TaskId
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Without the rules about deleted tasks and reopened items, which need the real database. */
class InMemoryInboxRepository : InboxRepository {
    private data class Row(
        val item: InboxItem,
        val taskId: TaskId? = null,
        val isDismissed: Boolean = false
    )

    private val rows = MutableStateFlow(emptyMap<InboxItemId, Row>())

    override val waiting: Flow<List<InboxItem>> = rows.map { rows ->
        rows.values.filter { it.taskId == null && !it.isDismissed }
            .map { it.item }
            .sortedByDescending { it.createdAt }
    }

    override val changes: Flow<Unit> = rows.map {}

    override suspend fun followed(source: InboxSource, account: String): List<FollowedItem> =
        rows.value.values
            .filter { it.item.source == source && it.item.account == account }
            .map { FollowedItem(it.item, it.taskId) }

    override suspend fun found(items: List<InboxItem>, at: Instant) = rows.update { old ->
        old + items.associate { it.id to (old[it.id]?.copy(item = it) ?: Row(it)) }
    }

    override suspend fun taken(id: InboxItemId, taskId: TaskId, at: Instant) =
        change(id) { it.copy(taskId = taskId) }

    override suspend fun dismiss(id: InboxItemId, at: Instant) =
        change(id) { it.copy(isDismissed = true) }

    override suspend fun restore(id: InboxItemId, at: Instant) =
        change(id) { it.copy(isDismissed = false) }

    override suspend fun left(ids: List<InboxItemId>, at: Instant) = rows.update {
        it - ids.toSet()
    }

    override suspend fun renamed(source: InboxSource, old: OldNames, account: String, at: Instant) =
        rows.update { rows ->
            rows.values.associate { row ->
                val isOld = row.item.source == source && row.item.account == old.account
                val item = if (isOld) {
                    row.item.copy(id = old.newId(row.item.id), account = account)
                } else {
                    row.item
                }
                item.id to row.copy(item = item)
            }
        }

    private fun change(id: InboxItemId, change: (Row) -> Row) = rows.update { old ->
        old[id]?.let { old + (id to change(it)) } ?: old
    }
}
