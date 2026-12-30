package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/** Which field of the quick add has the keyboard. */
@Stable
internal class QuickAddFocus(private var isInNotes: Boolean) {
    private val title = FocusRequester()
    private val notes = FocusRequester()

    val ofTitle = Modifier.focusRequester(title)
        .onFocusChanged { if (it.isFocused) this.isInNotes = false }
    val ofNotes = Modifier.focusRequester(notes)
        .onFocusChanged { if (it.isFocused) this.isInNotes = true }

    /** The notes get the keyboard, or will once they have their field. */
    fun goToNotes(areThere: Boolean) {
        isInNotes = true
        if (areThere) notes.requestFocus()
    }

    fun takeKeyboard(hasNotes: Boolean) =
        (if (isInNotes && hasNotes) notes else title).requestFocus()

    companion object {
        val Saver = Saver<QuickAddFocus, Boolean>({ it.isInNotes }, ::QuickAddFocus)
    }
}

/** Knows the field also after the phone is turned. */
@Composable
internal fun rememberQuickAddFocus(): QuickAddFocus =
    rememberSaveable(saver = QuickAddFocus.Saver) { QuickAddFocus(isInNotes = false) }

/**
 * Gives the keyboard to the field that had it last. It has to be called next to the fields, or they
 * may not be there yet.
 *
 * @param takesKeyboard turns true each time the user can start to type.
 */
@Composable
internal fun TakeKeyboard(focus: QuickAddFocus, takesKeyboard: Boolean, hasNotes: Boolean) =
    LaunchedEffect(focus, takesKeyboard, hasNotes) {
        if (takesKeyboard) focus.takeKeyboard(hasNotes)
    }
