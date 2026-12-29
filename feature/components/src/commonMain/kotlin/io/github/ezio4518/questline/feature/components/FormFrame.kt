package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/** With less height, the buttons would leave no room for the field above them. */
private val ROOM_FOR_BUTTONS = 200.dp

/** The [buttons] stay in sight below the [fields], as long as there is room for both. */
@Composable
internal fun FormFrame(
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    fields: @Composable ColumnScope.() -> Unit
) {
    val currentButtons by rememberUpdatedState(buttons)
    val movedButtons = remember { movableContentOf { currentButtons() } }
    BoxWithConstraints(modifier.padding(horizontal = Spacing.xl)) {
        // The keyboard takes most of the height from a phone that is held sideways.
        val isTight = maxHeight < ROOM_FOR_BUTTONS
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.m)
            ) {
                fields()
                if (isTight) movedButtons()
            }
            if (!isTight) movedButtons()
        }
    }
}

@Composable
internal fun FormHeading() {
    val words = QuestlineTheme.words
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text(words.newTask, style = MaterialTheme.typography.titleLarge)
        Text(
            text = words.quickAddHelp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
