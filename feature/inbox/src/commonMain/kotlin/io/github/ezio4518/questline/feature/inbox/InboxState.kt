package io.github.ezio4518.questline.feature.inbox

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.data.ConnectionState
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import kotlinx.datetime.LocalDate

/** @property key short enough for a tag, such as `PLAT-12` or `#12`. */
@Immutable
data class InboxRowState(
    val id: InboxItemId,
    val source: InboxSource,
    val key: String,
    val title: String,
    val url: String,
    val tags: List<String>
)

/**
 * @property isConnected this device reads at least one service itself.
 * @property needCare services whose login the user has to renew.
 * @property dismissed the last one, for as long as the user can take it back.
 */
@Immutable
data class InboxState(
    val items: List<InboxRowState>,
    val isConnected: Boolean = false,
    val needCare: List<InboxSource> = emptyList(),
    val dismissed: InboxRowState? = null
)

internal fun InboxItem.toRowState() = InboxRowState(id, source, shortKey, title, url, tags)

/** The repository of a pull request is a tag already. */
private val InboxItem.shortKey: String
    get() = key.indexOf('#').let { if (it < 0) key else key.substring(it) }

/** The user can't type a new login for a service that is only slow or offline. */
internal val ConnectionState.needsCare: Boolean
    get() = problem == ConnectProblem.WRONG_TOKEN || problem == ConnectProblem.NOT_ALLOWED

/** @param date null for the Vault. */
internal fun InboxItem.toNewTask(date: LocalDate?) = NewTask(
    details = TaskDetails(
        title = "$shortKey $title".trim().take(Task.MAX_TITLE_LENGTH),
        notes = "${tags.joinToString(" · ")}\n$url".trim()
    ),
    plannedDate = date
)
