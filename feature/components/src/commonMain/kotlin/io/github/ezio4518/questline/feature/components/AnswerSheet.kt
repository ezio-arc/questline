package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.coroutines.launch

/**
 * A sheet with one question.
 *
 * @param onClose the user leaves without an answer.
 * @param content gets a function that slides the sheet down and then carries out the answer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (slideDown: (answer: () -> Unit) -> Unit) -> Unit
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var isAnswered by remember { mutableStateOf(false) }
    // The answer takes the sheet away, so it has to be down first.
    val slideDown = { answer: () -> Unit ->
        if (!isAnswered) {
            isAnswered = true
            scope.launch { sheet.hide() }.invokeOnCompletion { answer() }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { if (!isAnswered) onClose() },
        modifier = modifier,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        content(slideDown)
    }
}

/** What a question looks like, in a sheet and in the panel. */
@Composable
fun QuestionColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        // On a phone held sideways, or with a large font, the choices need more than the height.
        modifier = modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content
    )
}

/** The task that a question is about. */
@Composable
fun QuestionTask(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        overflow = TextOverflow.Ellipsis,
        maxLines = 3,
        style = MaterialTheme.typography.bodyLarge
    )
}

val WIDE_BUTTON: Modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
