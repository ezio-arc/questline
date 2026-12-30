package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.connect.OldNames
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.TaskId
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/** @property taskId the task that the user made of [item], also when it is deleted by now. */
data class FollowedItem(val item: InboxItem, val taskId: TaskId?)

/** The stored items of other services. A deletion is a mark, as with the tasks. */
interface InboxRepository {
    /** Those that the user hasn't decided on, the newest first. */
    val waiting: Flow<List<InboxItem>>

    /** Something here changed. The first one comes at once. */
    val changes: Flow<Unit>

    /** Those that were still open over there at the last look, the dismissed ones too. */
    suspend fun followed(source: InboxSource, account: String): List<FollowedItem>

    /**
     * Saves what is new in [items]. One that was gone is open again and waits for the user. One that
     * is still here keeps its day, because the service may not know it ([InboxItem.createdAt]).
     */
    suspend fun found(items: List<InboxItem>, at: Instant)

    /**
     * The user makes the task [taskId] of it. The item goes on waiting until that task is there, so
     * this comes first, and nothing is lost or made twice when the app ends in between.
     */
    suspend fun taken(id: InboxItemId, taskId: TaskId, at: Instant)

    suspend fun dismiss(id: InboxItemId, at: Instant)

    /** Takes [dismiss] back. */
    suspend fun restore(id: InboxItemId, at: Instant)

    /**
     * Gives the items that an app saved under [old] the names of today, for [account]. What the user
     * did with them stays. A device with an older app can bring old ones again, so it is no work for
     * one time only.
     */
    suspend fun renamed(source: InboxSource, old: OldNames, account: String, at: Instant)

    /** They are done, or not the user's any more. Their text is removed. */
    suspend fun left(ids: List<InboxItemId>, at: Instant)
}
