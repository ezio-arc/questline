package io.github.ezio4518.questline.feature.components

import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.ezio4518.questline.core.rules.Occurrences
import io.github.ezio4518.questline.core.words.asQuestion
import io.github.ezio4518.questline.core.words.whichOnes
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

/**
 * Asked before a repeating task goes away.
 *
 * @param action the button that the user tapped.
 * @param title of the task, or null when the button is about many.
 */
@Composable
fun WhichOnesContent(
    action: String,
    title: String?,
    onChoose: (Occurrences) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val words = QuestlineTheme.words
    QuestionColumn(modifier) {
        Text(
            text = asQuestion(action),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge
        )
        title?.let { QuestionTask(it) }
        Text(
            text = words.whichOnes(isOneTask = title != null),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = { onChoose(Occurrences.ONLY_THIS) }, modifier = WIDE_BUTTON) {
            Text(words.onlyThisOne)
        }
        FilledTonalButton(onClick = { onChoose(Occurrences.ALL) }, modifier = WIDE_BUTTON) {
            Text(words.allOfThem)
        }
        TextButton(onClick = onCancel, modifier = WIDE_BUTTON) { Text(words.cancel) }
    }
}

/** [WhichOnesContent] above the screen. */
@Composable
fun WhichOnesSheet(
    action: String,
    title: String?,
    onChoose: (Occurrences) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) = AnswerSheet(onCancel, modifier) { slideDown ->
    WhichOnesContent(
        action = action,
        title = title,
        onChoose = { which -> slideDown { onChoose(which) } },
        onCancel = { slideDown(onCancel) }
    )
}

@Preview
@Composable
private fun WhichOnesPreview() = QuestlineTheme {
    WhichOnesContent("Delete", "Water the plants", onChoose = {}, onCancel = {})
}
