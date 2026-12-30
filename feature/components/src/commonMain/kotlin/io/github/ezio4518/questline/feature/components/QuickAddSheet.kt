package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.coroutines.launch

/**
 * The bar at the bottom of a screen, and the sheet that it opens. Back and a tap beside the sheet
 * are easily an accident, so what is typed is there again the next time. Only Cancel drops it.
 *
 * @param onAdd gets what to do when nothing could be saved: the sheet is back with the same text.
 * @param isForVault where a task goes when no day is typed.
 * @param area chosen in the form at first.
 */
@Composable
fun QuickAdder(
    today: AppDay,
    onAdd: (typed: QuickAdd, onFail: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    isForVault: Boolean = false,
    area: Area? = null
) {
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable(stateSaver = QuickAddInput.Saver) {
        mutableStateOf(QuickAddInput())
    }
    var failures by remember { mutableIntStateOf(0) }
    val cursor = LocalRowCursor.current
    fun close() {
        isAdding = false
        cursor?.listen()
    }
    QuickAddBar(
        onClick = {
            if (input.isBlank) input = QuickAddInput(area = area)
            isAdding = true
        },
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                ScaffoldDefaults.contentWindowInsets
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .padding(horizontal = Spacing.l, vertical = Spacing.m)
    )
    if (isAdding) {
        // The sheet that slid out stays out, so each failure needs a new one.
        key(failures) {
            InputSheet(
                input = input,
                onInputChange = { input = it },
                today = today,
                onAdd = {
                    val sent = input
                    input = QuickAddInput()
                    close()
                    onAdd(it) {
                        if (input.isBlank) input = sent
                        failures++
                        isAdding = true
                    }
                },
                onCancel = {
                    input = QuickAddInput()
                    close()
                },
                onDismiss = ::close,
                isForVault = isForVault
            )
        }
    }
}

/** Looks like a text field, and only opens the real one. */
@Composable
fun QuickAddBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = Spacing.l),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(QuestlineIcons.Add, contentDescription = null, tint = colors.primary)
            Text(
                text = QuestlineTheme.words.addTask,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

/**
 * Keeps what the user types, also when the phone is turned, and opens the keyboard at once.
 *
 * @param start stands in the field at first.
 */
@Composable
fun QuickAddSheet(
    today: AppDay,
    onAdd: (QuickAdd) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    start: QuickAddInput = QuickAddInput()
) {
    var input by rememberSaveable(stateSaver = QuickAddInput.Saver) {
        mutableStateOf(start)
    }
    InputSheet(input, { input = it }, today, onAdd, onDismiss, onDismiss, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputSheet(
    input: QuickAddInput,
    onInputChange: (QuickAddInput) -> Unit,
    today: AppDay,
    onAdd: (QuickAdd) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isForVault: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isClosing by remember { mutableStateOf(false) }

    // It slides out first, and [then] also comes when the screen goes away during that.
    fun close(then: () -> Unit) {
        if (isClosing) return
        isClosing = true
        scope.launch { sheet.hide() }.invokeOnCompletion { then() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        QuickAddForm(
            input = input,
            today = today,
            onInputChange = onInputChange,
            onAdd = { typed -> close { onAdd(typed) } },
            onCancel = { close(onCancel) },
            isForVault = isForVault,
            modifier = Modifier.padding(bottom = Spacing.l),
            takesKeyboard = true
        )
    }
}

@Preview
@Composable
private fun QuickAddBarPreview() {
    QuestlineTheme { QuickAddBar(onClick = {}) }
}
