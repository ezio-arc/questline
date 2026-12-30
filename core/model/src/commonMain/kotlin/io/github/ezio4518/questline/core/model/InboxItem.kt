package io.github.ezio4518.questline.core.model

import kotlin.jvm.JvmInline
import kotlin.time.Instant

/** Where the items of the inbox come from. The names are stored and synced. */
enum class InboxSource { JIRA, GITHUB }

/** The same on every device, so that two devices that find one item keep one row. */
@JvmInline
value class InboxItemId(val value: String)

/**
 * Something that waits for the user in another service. It is no task until the user says so.
 *
 * @property account who it waits for in that service.
 * @property key how the service calls it, such as `PLAT-12` or `octo/api#12`.
 * @property tags at most [MAX_TAGS], in the order in which they are shown.
 * @property createdAt when it was made over there, or when it began to wait for the user, as far as
 * somebody knows.
 */
data class InboxItem(
    val id: InboxItemId,
    val source: InboxSource,
    val account: String,
    val key: String,
    val title: String,
    val url: String,
    val tags: List<String>,
    val createdAt: Instant
) {
    companion object {
        const val MAX_TAGS = 3
    }
}
