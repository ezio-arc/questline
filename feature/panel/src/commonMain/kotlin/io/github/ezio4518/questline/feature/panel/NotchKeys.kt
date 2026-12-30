package io.github.ezio4518.questline.feature.panel

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import io.github.ezio4518.questline.feature.components.RowCursor

private val ARROWS = setOf(Key.DirectionUp, Key.DirectionDown)

/**
 * A click takes the focus away from the rows. They get the keys back with an arrow, and at once when
 * the clicked button is gone, as Undo is.
 *
 * @param isFree nothing above the rows needs the keys.
 */
internal fun Modifier.givesKeysBackTo(cursor: RowCursor, isFree: Boolean): Modifier =
    onFocusChanged { if (isFree && !it.hasFocus) cursor.listen() }
        .onKeyEvent {
            val isUsed = isFree && it.key in ARROWS && it.type == KeyEventType.KeyDown
            if (isUsed) cursor.listen()
            isUsed
        }
