package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.emptyText
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/**
 * One tier of the day. A drag past its heading puts a task into the next tier.
 *
 * @param area the only one that is shown, or null for all of them.
 */
fun LazyListScope.tierList(
    tier: Tier,
    drag: SectionDrag<Tier>,
    onAction: (TaskAction) -> Unit,
    area: Area? = null
) = section(
    key = tier,
    drag = drag,
    onAction = onAction,
    heading = { list, modifier -> TierHeading(list.key, list.tasks.size, modifier) },
    empty = { EmptyTier(tier, area, it) },
    moves = { tasks, index -> movesInside(tier, tasks, index) }
)

/** Rows that stay where they are. */
fun LazyListScope.taskRows(tasks: List<TaskRowState>, onAction: (TaskAction) -> Unit) {
    items(tasks, key = { it.id.value }, contentType = { "task" }) { task ->
        TaskRow(
            task = task,
            onAction = onAction,
            modifier = moving().padding(bottom = Spacing.s)
        )
    }
}

/** One step up and one step down, as far as there is room. */
internal fun movesInside(tier: Tier, tasks: List<TaskRowState>, index: Int): List<TaskAction.Move> {
    val id = tasks[index].id
    return listOfNotNull(
        TaskAction.Move(id, tier, tasks.getOrNull(index - 2)?.id, Direction.UP)
            .takeIf { index > 0 },
        tasks.getOrNull(index + 1)?.let { TaskAction.Move(id, tier, it.id, Direction.DOWN) }
    )
}

@Composable
private fun TierHeading(tier: Tier, count: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val color = if (tier == Tier.MAIN) colors.primary else colors.onSurfaceVariant
    Row(
        modifier = modifier
            .padding(top = Spacing.xl, bottom = Spacing.s)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val dot = Modifier.size(7.dp)
        Box(
            if (tier == Tier.BONUS) {
                dot.border(1.dp, color, CircleShape)
            } else {
                dot.background(color, CircleShape)
            }
        )
        Text(
            text = QuestlineTheme.words.tier(tier),
            color = color,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = count.toString(),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun EmptyTier(tier: Tier, area: Area?, modifier: Modifier = Modifier) {
    val words = QuestlineTheme.words
    Text(
        text = when {
            area != null -> area.emptyText
            tier == Tier.MAIN -> words.emptyMain
            else -> words.emptyTier
        },
        modifier = modifier.padding(vertical = Spacing.xs),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
    )
}

@Preview
@Composable
private fun TierListPreview() {
    val tasks = listOf("Finish Q4 planning doc", "Gym, legs day").map {
        TaskRowState(TaskId(it), it, Tier.MAIN)
    }
    QuestlineTheme {
        val list = rememberLazyListState()
        val drag = rememberSectionDrag(listOf(Section(Tier.MAIN, tasks)), list) { _, _, _ -> false }
        LazyColumn(state = list) { tierList(Tier.MAIN, drag, onAction = {}) }
    }
}
