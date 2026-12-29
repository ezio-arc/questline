package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import io.github.ezio4518.questline.core.words.DetailsTexts

private const val MAX_LINES = 4

/**
 * The notes of a task that is not there yet. Enter starts a new line in them.
 *
 * @param takesKeyboard the user asked for the field just now.
 */
@Composable
internal fun NotesField(
    notes: String,
    onNotesChange: (String) -> Unit,
    isTooLong: Boolean,
    takesKeyboard: Boolean,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(notes.withCursorAtEnd())
    }
    OutlinedTextField(
        value = typed.showing(notes),
        onValueChange = {
            typed = it
            if (it.text != notes) onNotesChange(it.text)
        },
        modifier = modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(DetailsTexts.NOTES) },
        supportingText = if (isTooLong) {
            { Text(DetailsTexts.NOTES_TOO_LONG) }
        } else {
            null
        },
        isError = isTooLong,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        maxLines = MAX_LINES,
        shape = MaterialTheme.shapes.small
    )
    LaunchedEffect(takesKeyboard) { if (takesKeyboard) focus.requestFocus() }
}
