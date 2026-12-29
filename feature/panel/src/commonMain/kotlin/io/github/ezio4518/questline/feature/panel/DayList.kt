package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.AreaFilter
import io.github.ezio4518.questline.feature.components.CleanSweepCard
import io.github.ezio4518.questline.feature.components.Fold
import io.github.ezio4518.questline.feature.components.RowKeys
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.rememberSectionDrag
import io.github.ezio4518.questline.feature.components.taskRows
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.tierList
import io.github.ezio4518.questline.feature.today.TodayState
import io.github.ezio4518.questline.feature.today.doneToday

/** Bonus Quest stays in the app. The panel is for what the day is about. */
private val TIERS = listOf(Tier.MAIN, Tier.SIDE)

/**
 * The tasks of the day, for the edge panel of a phone and the notch of a Mac.
 *
 * @param area the only one that is shown, or null for all of them.
 * @param top what comes before the tasks and scrolls with them.
 */
@Composable
internal fun DayList(
    today: TodayState,
    area: Area?,
    onAreaChoose: (Area?) -> Unit,
    onAction: (TaskAction) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    top: LazyListScope.() -> Unit = {}
) {
    val listState = rememberLazyListState()
    val shown = today.only(area)
    val tiers = shown.tiers.filter { it.key in TIERS }
    val drag = rememberSectionDrag(tiers, listState) { task, tier, below ->
        onAction(TaskAction.Move(task.id, tier, below?.id))
        true
    }
    var showsTomorrow by remember(today.date) { mutableStateOf(false) }
    var showsDone by remember(today.date) { mutableStateOf(true) }
    val rows = tiers.flatMap { it.tasks } +
        (if (today.isSwept && showsTomorrow) shown.tomorrow else emptyList()) +
        (if (showsDone) shown.done else emptyList())
    RowKeys(rows, listState, onAction, modifier) {
        LazyColumn(state = listState, contentPadding = contentPadding) {
            top()
            if (!today.isEmpty) {
                item(key = "areas") { AreaFilter(area, onAreaChoose) }
            }
            if (area == null && tiers.all { it.tasks.isEmpty() } && today.mainTotal == 0) {
                item(key = "empty") {
                    Text(
                        text = QuestlineTheme.words.emptyToday,
                        modifier = Modifier.padding(vertical = 40.dp),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            } else {
                for (tier in TIERS) {
                    if (tier == Tier.MAIN && today.isSwept) {
                        item(key = "swept") { CleanSweepCard(Modifier.padding(top = Spacing.l)) }
                    } else {
                        tierList(tier, drag, onAction)
                    }
                }
                if (today.isSwept) {
                    tomorrow(shown.tomorrow, showsTomorrow, { showsTomorrow = it }, onAction)
                }
            }
            doneToday(shown.done, showsDone, { showsDone = !showsDone }, onAction)
        }
    }
}

/** The day is won, so the next one can be looked at. */
private fun LazyListScope.tomorrow(
    tasks: List<TaskRowState>,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onAction: (TaskAction) -> Unit
) {
    item(key = "tomorrow") {
        val words = QuestlineTheme.words
        Fold(
            text = "${words.rituals.tomorrow} · ${tasks.size}",
            isOpen = isOpen,
            onToggle = { onOpenChange(!isOpen) },
            color = MaterialTheme.colorScheme.primary
        )
        if (isOpen && tasks.isEmpty()) {
            Text(
                text = words.rituals.nothingTomorrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
    if (isOpen) taskRows(tasks, onAction)
}
