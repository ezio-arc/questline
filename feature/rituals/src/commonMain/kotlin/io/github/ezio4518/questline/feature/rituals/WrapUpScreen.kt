package io.github.ezio4518.questline.feature.rituals

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.longText
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.TriageChoice
import io.github.ezio4518.questline.feature.components.TriageRow
import io.github.ezio4518.questline.feature.components.taskRows
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/** See what got done, decide on the rest, and have a look at tomorrow. */
@Composable
fun WrapUpScreen(
    state: WrapUpState,
    onAction: (TaskAction) -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    val words = QuestlineTheme.words
    RitualFrame(
        title = words.rituals.name(Ritual.WRAP_UP),
        detail = state.date.longText(),
        finish = words.rituals.wrapUpDone,
        onFinish = onFinish,
        onClose = onClose,
        messageBar = messageBar,
        modifier = modifier,
        rows = remember(state) { state.done + state.open + state.tomorrow },
        onAction = onAction.withoutMoves()
    ) {
        if (state.done.isNotEmpty()) {
            heading("done", "${words.doneToday} · ${state.done.size}")
            taskRows(state.done, onAction)
        }
        heading(
            key = "open",
            text = words.rituals.stillOpen,
            ifEmpty = words.rituals.nothingLeft.takeIf { state.open.isEmpty() }
        )
        openTasks(state, words, onAction)
        heading(
            key = "tomorrow",
            text = words.rituals.tomorrow,
            ifEmpty = words.rituals.nothingTomorrow.takeIf { state.tomorrow.isEmpty() }
        )
        taskRows(state.tomorrow, onAction)
    }
}

private fun LazyListScope.openTasks(
    state: WrapUpState,
    words: Words,
    onAction: (TaskAction) -> Unit
) = items(state.open, key = { it.id.value }, contentType = { "triage" }) { task ->
    TriageRow(
        task = task,
        choices = listOfNotNull(
            TriageChoice(words.done) { onAction(TaskAction.ChangeDone(task.id, done = true)) },
            TriageChoice(words.push) { onAction(TaskAction.Push(task.id)) },
            TriageChoice(words.mainTomorrow) {
                onAction(TaskAction.Push(task.id, toMain = true))
            }.takeIf { task.id !in state.onTheWayToMain },
            TriageChoice(words.vault) { onAction(TaskAction.SendToVault(task.id)) }
        ),
        onOpen = { onAction(TaskAction.Open(task.id)) },
        modifier = Modifier.animateItem().padding(bottom = Spacing.s)
    )
}
