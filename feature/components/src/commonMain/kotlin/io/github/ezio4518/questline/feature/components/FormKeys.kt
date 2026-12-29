package io.github.ezio4518.questline.feature.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

internal val KeyEvent.isEnter: Boolean get() = key == Key.Enter || key == Key.NumPadEnter

internal val KeyEvent.hasModifier: Boolean
    get() = isShiftPressed || isAltPressed || isCtrlPressed || isMetaPressed

/** Takes a key away from the text field, which would type it. */
internal fun Modifier.onPress(isMeant: (KeyEvent) -> Boolean, action: () -> Unit): Modifier =
    onPreviewKeyEvent { event ->
        val isForUs = isMeant(event)
        if (isForUs && event.type == KeyEventType.KeyDown) action()
        isForUs
    }
