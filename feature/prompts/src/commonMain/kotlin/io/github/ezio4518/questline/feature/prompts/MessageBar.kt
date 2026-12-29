package io.github.ezio4518.questline.feature.prompts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.github.ezio4518.questline.feature.components.isCelebrating
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.coroutines.delay

private const val SHOWN_MS = 5_000L

/**
 * Says [message] for 5 seconds, or longer for somebody who set their phone to need more time. The
 * time starts once nothing covers it any more, such as the celebration of the day.
 *
 * @param sideSpace to the left and to the right of the bar.
 * @param isCovered something else than the celebration is above the bar.
 */
@Composable
fun MessageBar(
    message: Message?,
    onUndo: (Message) -> Unit,
    onTimeUp: (Message) -> Unit,
    modifier: Modifier = Modifier,
    sideSpace: Dp = Spacing.l,
    isCovered: Boolean = false
) {
    if (message == null) return
    val words = QuestlineTheme.words
    val currentOnTimeUp by rememberUpdatedState(onTimeUp)
    val accessibility = LocalAccessibilityManager.current
    val isHidden = isCovered || isCelebrating()
    LaunchedEffect(message, accessibility, isHidden) {
        if (isHidden) return@LaunchedEffect
        val time = accessibility?.calculateRecommendedTimeoutMillis(
            originalTimeoutMillis = SHOWN_MS,
            containsText = true,
            containsControls = message.hasUndo
        )
        delay(time ?: SHOWN_MS)
        currentOnTimeUp(message)
    }
    Snackbar(
        modifier = modifier
            .padding(horizontal = sideSpace, vertical = Spacing.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
        action = if (message.hasUndo) {
            { TextButton(onClick = { onUndo(message) }) { Text(words.undo) } }
        } else {
            null
        },
        shape = MaterialTheme.shapes.small,
        containerColor = if (message.finished == null) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            QuestlineTheme.signals.doneContainer.compositeOver(MaterialTheme.colorScheme.background)
        },
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        if (message.finished == null) {
            val aloud = message.aloud?.invoke(words)
            Text(
                text = message.text(words),
                modifier = Modifier.semantics { aloud?.let { contentDescription = it } }
            )
        } else {
            Win(message.text(words), message.finished)
        }
    }
}

@Composable
private fun Win(text: String, title: String) {
    Column {
        Text(
            text = text,
            color = QuestlineTheme.signals.done,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = title,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
