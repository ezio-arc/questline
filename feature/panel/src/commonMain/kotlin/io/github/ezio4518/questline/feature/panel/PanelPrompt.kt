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
import io.github.ezio4518.questline.feature.prompts.ConfirmPushContent
import io.github.ezio4518.questline.feature.prompts.FinalBossContent
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer

/** The rows below hold the keys until something takes them. */
@Composable
private fun enterKey(action: () -> Unit): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return Modifier
        .onKeyEvent { event ->
            val isEnter = event.key == Key.Enter && event.type == KeyEventType.KeyDown
            if (isEnter) action()
            isEnter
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
    val confirm = { if (prompt is Prompt.ConfirmPush) onAnswer(PromptAnswer.Push(prompt.id)) }
    PanelSheet(
        close,
        modifier.then(
            if (LocalRowCursor.current ==
                null
            ) {
                Modifier
            } else {
                enterKey(confirm)
            }
        )
    ) {
        when (prompt) {
            is Prompt.ConfirmPush -> ConfirmPushContent(
                title = prompt.title,
                onPush = { onAnswer(PromptAnswer.Push(prompt.id)) },
                onKeep = close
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
