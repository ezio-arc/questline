package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.ezio4518.questline.core.words.CopiedTexts
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlinx.datetime.LocalDate

/** What has to do with a message that the user copied: read it, and find its title. */
@Composable
internal fun ColumnScope.CopiedPart(
    input: QuickAddInput,
    today: LocalDate,
    onInputChange: (QuickAddInput) -> Unit
) {
    if (input.text.isEmpty() && input.notes.isNullOrBlank()) {
        FromCopied(today) { onInputChange(it.copy(area = input.area)) }
    }
    if (input.foundNothing) {
        Text(
            text = CopiedTexts.NOTHING_COPIED,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
    input.untitled?.let { message ->
        BetterTitle(message) {
            val titled = QuickAddInput.of(it, today)
            onInputChange(titled.copy(area = input.area, notes = input.notes))
        }
    }
}

@Composable
private fun FromCopied(today: LocalDate, onRead: (QuickAddInput) -> Unit) {
    val copied = LocalCopied.current ?: return
    // Android answers only the window that has the keyboard.
    val isFocused = LocalWindowInfo.current.isWindowFocused
    if (remember(isFocused) { copied.isThere() }) {
        TextButton(
            onClick = { onRead(QuickAddInput.ofCopied(copied.message(), today)) }
        ) { Text(QuestlineTheme.words.fromCopied) }
    }
}
