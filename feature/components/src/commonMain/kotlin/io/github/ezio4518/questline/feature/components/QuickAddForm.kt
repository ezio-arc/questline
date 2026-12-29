package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.rules.readMessage
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.rules.toNewTaskForVault
import io.github.ezio4518.questline.core.words.DetailsTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.landsIn
import io.github.ezio4518.questline.core.words.minutesText
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.core.words.textOn
import io.github.ezio4518.questline.core.words.textSeenFrom
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.theme.mainRow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * The quick-add line, with everything it understood shown live.
 *
 * The caller keeps [input] and passes the new one back after [onInputChange]. Only the place of the
 * cursor lives here.
 *
 * @param fieldModifier for the text field alone, such as a request for the keyboard.
 * @param isForVault where the task goes when no day is typed.
 */
@Composable
fun QuickAddForm(
    input: QuickAddInput,
    today: AppDay,
    onInputChange: (QuickAddInput) -> Unit,
    onAdd: (QuickAdd) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    isForVault: Boolean = false
) {
    val words = QuestlineTheme.words
    val read = remember(input, today) { input.read(today.date) }
    // Notes that came with a message leave the keyboard to the title.
    var asksForNotes by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.padding(horizontal = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m)
    ) {
        Column(
            // On a phone held sideways the keyboard leaves less height than the form needs.
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)
        ) {
            Text(words.newTask, style = MaterialTheme.typography.titleLarge)
            Text(
                text = words.quickAddHelp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            QuickAddField(
                input = input,
                read = read,
                onInputChange = onInputChange,
                onAdd = onAdd,
                modifier = fieldModifier
            )
            // The chips have room of their own, and the notch has little.
            Column {
                Understood(read, today, isForVault) { onInputChange(input.without(it)) }
                input.notes?.let { notes ->
                    NotesField(
                        notes = notes,
                        onNotesChange = { onInputChange(input.copy(notes = it)) },
                        isTooLong = read.hasTooLongNotes,
                        takesKeyboard = asksForNotes,
                        modifier = Modifier.padding(vertical = Spacing.xs)
                    )
                }
                AreaPicker(read.area, { onInputChange(input.inArea(it, today.date)) })
            }
            if (input.text.isEmpty() && input.notes.isNullOrBlank()) {
                FromCopied(today.date) { onInputChange(it.orInArea(input.area, today.date)) }
            }
            input.untitled?.let { message ->
                BetterTitle(message) {
                    val titled = QuickAddInput.of(it, today.date)
                    onInputChange(titled.copy(area = input.area, notes = input.notes))
                }
            }
        }
        Buttons(
            canAdd = read.canBeAdded,
            onAdd = { onAdd(read) },
            onCancel = onCancel,
            onNotesAsk = {
                asksForNotes = true
                onInputChange(input.copy(notes = ""))
            }.takeIf { input.notes == null }
        )
    }
}

/** @param onNotesAsk null once the notes have their field. */
@Composable
private fun Buttons(
    canAdd: Boolean,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onNotesAsk: (() -> Unit)?
) {
    val words = QuestlineTheme.words
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        onNotesAsk?.let { TextButton(onClick = it) { Text(DetailsTexts.ADD_NOTES) } }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End)
        ) {
            TextButton(onClick = onCancel) { Text(words.cancel) }
            Button(onClick = onAdd, enabled = canAdd) { Text(words.add) }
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
            onClick = {
                copied.read()?.let { readMessage(it.text, it.isFromWork) }
                    ?.let { onRead(QuickAddInput.of(it, today)) }
            }
        ) { Text(QuestlineTheme.words.fromCopied) }
    }
}

@Composable
private fun QuickAddField(
    input: QuickAddInput,
    read: QuickAdd,
    onInputChange: (QuickAddInput) -> Unit,
    onAdd: (QuickAdd) -> Unit,
    modifier: Modifier = Modifier
) {
    val words = QuestlineTheme.words
    val colors = MaterialTheme.colorScheme
    val addIfPossible = { if (read.canBeAdded) onAdd(read) }
    // With a plain String the cursor jumps to the start of the text when the phone is turned.
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(input.text.withCursorAtEnd())
    }
    // Two changes can come before the next recomposition, and [input] is still the old one then.
    var lastText by remember(input.text) { mutableStateOf(input.text) }
    OutlinedTextField(
        value = typed.showing(input.text),
        onValueChange = {
            typed = it
            if (it.text != lastText) onInputChange(input.edited(it.text))
            lastText = it.text
        },
        // A real keyboard doesn't send ImeAction.Done. Its Enter would only start a new line.
        modifier = modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            if (event.isEnter && event.type == KeyEventType.KeyDown) addIfPossible()
            event.isEnter
        },
        placeholder = { Text(words.quickAddExample) },
        supportingText = if (read.isTooLong) {
            { Text(words.titleTooLong) }
        } else {
            null
        },
        isError = read.isTooLong,
        visualTransformation = TokenHighlight(
            ranges = read.tokens.map { it.range },
            style = SpanStyle(color = colors.primary, background = colors.mainRow)
        ),
        // Autocorrect would turn `tmrw` into another word.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { addIfPossible() }),
        maxLines = 3,
        shape = MaterialTheme.shapes.small
    )
}

internal fun String.withCursorAtEnd() = TextFieldValue(this, TextRange(length))

/** Keeps the cursor, unless [text] was changed from somewhere else. */
internal fun TextFieldValue.showing(text: String): TextFieldValue =
    takeIf { it.text == text } ?: text.withCursorAtEnd()

private val KeyEvent.isEnter: Boolean get() = key == Key.Enter || key == Key.NumPadEnter

/**
 * A chip for each part that was understood, and where the task goes. A tap puts the part back into
 * the title.
 */
@Composable
private fun Understood(
    read: QuickAdd,
    today: AppDay,
    isForVault: Boolean,
    onRemove: (List<QuickAdd.Token>) -> Unit
) {
    // The area has chips of its own.
    val byKind = read.tokens.filter { it.kind != QuickAdd.Kind.AREA }.groupBy { it.kind }
    val words = QuestlineTheme.words
    Column {
        Text(
            text = read.goal(words, today.date, isForVault),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        if (byKind.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                for ((kind, tokens) in byKind) {
                    PartChip(read.label(kind, words, today), onClick = { onRemove(tokens) })
                }
            }
        }
    }
}

@Composable
private fun PartChip(label: String, onClick: () -> Unit) {
    val words = QuestlineTheme.words
    val colors = MaterialTheme.colorScheme
    InputChip(
        selected = false,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier
            .leavesFocusWhereItIs()
            .semantics { contentDescription = words.removeToken(label) },
        trailingIcon = {
            Icon(
                imageVector = QuestlineIcons.Close,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        shape = CircleShape,
        colors = InputChipDefaults.inputChipColors(
            containerColor = colors.surfaceContainerHighest,
            labelColor = colors.onSurface
        ),
        border = null
    )
}

private fun QuickAdd.goal(words: Words, today: LocalDate, isForVault: Boolean): String {
    if (tokens.none { it.kind != QuickAdd.Kind.AREA }) {
        return if (isForVault) words.quickAddDefaultInVault else words.quickAddDefault
    }
    val task = if (isForVault) toNewTaskForVault() else toNewTask()
    return words.landsIn(task.plannedDate, task.tier, today)
}

private fun QuickAdd.label(kind: QuickAdd.Kind, words: Words, today: AppDay) = when (kind) {
    QuickAdd.Kind.DATE -> plannedDate.textSeenFrom(today.date)
    QuickAdd.Kind.TIME -> reminderTime?.textOn(today.copy(date = plannedDate))
    QuickAdd.Kind.TIER -> words.tier(tier)
    QuickAdd.Kind.REPEAT -> repeatRule?.text()
    QuickAdd.Kind.ESTIMATE -> estimateMin?.let(::minutesText)
    QuickAdd.Kind.AREA -> area?.text
}.orEmpty()

/** Colours the understood parts inside the text field, and leaves the text itself alone. */
private data class TokenHighlight(val ranges: List<IntRange>, val style: SpanStyle) :
    VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = buildAnnotatedString {
            append(text)
            ranges.filter { it.last < text.length }
                .forEach { addStyle(style, start = it.first, end = it.last + 1) }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

@Preview
@Composable
private fun QuickAddFormPreview() {
    var input by remember { mutableStateOf(QuickAddInput("pay rent tmrw 9am !")) }
    QuestlineTheme {
        QuickAddForm(
            input = input,
            today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0)),
            onInputChange = { input = it },
            onAdd = {},
            onCancel = {}
        )
    }
}
