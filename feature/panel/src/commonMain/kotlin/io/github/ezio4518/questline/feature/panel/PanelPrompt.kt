package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import io.github.ezio4518.questline.feature.components.DateForm
import io.github.ezio4518.questline.feature.components.LocalRowCursor
import io.github.ezio4518.questline.feature.components.WhichOnesContent
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.prompts.ConfirmPushContent
import io.github.ezio4518.questline.feature.prompts.FinalBossContent
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.prompts.label

/** What Enter says to the open question. Null where the user has to choose something first. */
internal fun Prompt.answerOfEnter(): PromptAnswer? =
    if (this is Prompt.ConfirmPush) PromptAnswer.Push(id) else null

/**
 * Takes the keys from the rows below, which hold them until something else does.
 *
 * @param action what Enter does, or null to leave that key alone.
 */
@Composable
private fun Modifier.takesKeys(action: (() -> Unit)?): Modifier {
    if (LocalRowCursor.current == null) return this
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return onKeyEvent { event ->
        val isEnter = event.key == Key.Enter && event.type == KeyEventType.KeyDown
        if (isEnter) action?.invoke()
        isEnter && action != null
    }
        .focusRequester(focus)
        .focusable()
}

/** The open question. Final Boss ignores [PromptAnswer.Close]. */
@Composable
internal fun PanelPrompt(
    prompt: Prompt,
    onAnswer: (PromptAnswer) -> Unit,
    modifier: Modifier = Modifier
) {
    val close = { onAnswer(PromptAnswer.Close) }
    val confirm = prompt.answerOfEnter()?.let { { onAnswer(it) } }
    PanelSheet(close, modifier.takesKeys(confirm)) {
        when (prompt) {
            is Prompt.ConfirmPush -> ConfirmPushContent(
                title = prompt.title,
                onPush = { confirm?.invoke() },
                onKeep = close
            )

            is Prompt.WhichOnes -> WhichOnesContent(
                action = prompt.wayOut.label(QuestlineTheme.words),
                title = prompt.title,
                onChoose = { onAnswer(PromptAnswer.Leave(prompt.id, prompt.wayOut, it)) },
                onCancel = close
            )

            is Prompt.FinalBoss -> FinalBossContent(
                prompt = prompt,
                onChoice = { onAnswer(PromptAnswer.Choose(prompt.id, it)) }
            )

            is Prompt.PickDate -> DateForm(
                selected = prompt.planned,
                first = prompt.today,
                onPick = { onAnswer(PromptAnswer.Date(prompt.id, it)) },
                onDismiss = close
            )
        }
    }
}
