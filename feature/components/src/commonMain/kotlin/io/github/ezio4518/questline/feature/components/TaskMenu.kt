package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

/**
 * Everything that can be done to [task].
 *
 * @param description the one of [RowMenu].
 * @param offersDetails for a row that a tap may not open.
 * @param moves the steps inside its tier.
 */
@Composable
fun TaskMenu(
    task: TaskRowState,
    onAction: (TaskAction) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    state: RowMenuState = remember { RowMenuState() },
    offersDetails: Boolean = false,
    moves: List<TaskAction.Move> = emptyList()
) {
    val words = QuestlineTheme.words
    val details = listOfNotNull(TaskAction.Open(task.id).takeIf { offersDetails })
    val items = (details + task.menu(moves)).map { action ->
        RowMenuItem(words.label(action), action.icon) { onAction(action) }
    }
    RowMenu(items, description, modifier, state)
}

private val TaskAction.icon: ImageVector
    get() = when (this) {
        is TaskAction.Open -> QuestlineIcons.ChevronRight
        is TaskAction.ChangeDone -> QuestlineIcons.Check
        is TaskAction.Push -> QuestlineIcons.Forward
        is TaskAction.PlanToday -> QuestlineIcons.Bolt
        is TaskAction.PickDate, is TaskAction.PlanFor -> QuestlineIcons.Event
        is TaskAction.SendToVault -> QuestlineIcons.Vault
        is TaskAction.Move -> when (step) {
            null -> QuestlineIcons.Swap
            Direction.UP -> QuestlineIcons.Up
            Direction.DOWN -> QuestlineIcons.Down
        }

        is TaskAction.Duplicate -> QuestlineIcons.Copy
        is TaskAction.Delete -> QuestlineIcons.Delete
    }
