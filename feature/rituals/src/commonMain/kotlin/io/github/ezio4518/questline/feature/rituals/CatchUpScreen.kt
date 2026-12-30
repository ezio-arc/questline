package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.words.textSeenFrom
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TriageChoice
import io.github.ezio4518.questline.feature.components.taskRows
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

/** What the days without the app left behind, and two ways to be through with all of it. */
@Composable
fun CatchUpScreen(
    state: CatchUpState,
    onAction: (TaskAction) -> Unit,
    onMoveAll: () -> Unit,
    onVaultAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    val words = QuestlineTheme.words
    val detail =
        if (state.count > 0) words.rituals.waited(state.count) else words.rituals.nothingLeft
    RitualFrame(
        title = words.rituals.catchUp,
        detail = detail,
        finish = if (state.isDecided) words.done else words.rituals.moveAllToToday,
        onFinish = if (state.isDecided) onClose else onMoveAll,
        onClose = onClose,
        messageBar = messageBar,
        modifier = modifier,
        otherFinish = TriageChoice(words.sendAllToVault, onVaultAll).takeUnless { state.isDecided },
        rows = remember(state) { state.days.flatMap { it.tasks } },
        onAction = onAction.withoutMoves()
    ) {
        for (day in state.days) {
            heading(day.key.toString(), day.key.textSeenFrom(state.today))
            taskRows(day.tasks, onAction)
        }
    }
}
