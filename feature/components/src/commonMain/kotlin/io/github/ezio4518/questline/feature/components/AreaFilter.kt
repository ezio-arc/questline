package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/** @param chosen null shows the tasks of every area, and those without one. */
@Composable
fun AreaFilter(chosen: Area?, onChoose: (Area?) -> Unit, modifier: Modifier = Modifier) {
    val words = QuestlineTheme.words
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s)
    ) {
        for (area in listOf(null) + Area.entries) {
            FilterChip(
                selected = area == chosen,
                onClick = { onChoose(area) },
                label = { Text(area?.text ?: words.allAreas) },
                modifier = Modifier.semantics {
                    role = Role.RadioButton
                    // "All" alone doesn't say of what.
                    if (area == null) contentDescription = words.allAreasSpoken
                }
            )
        }
    }
}

/** Sets the area of one task. A second tap takes it away again, because a task needs none. */
@Composable
internal fun AreaPicker(chosen: Area?, onChoose: (Area?) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        for (area in Area.entries) {
            FilterChip(
                selected = area == chosen,
                onClick = { onChoose(area.takeIf { it != chosen }) },
                label = { Text(area.text) },
                modifier = Modifier.leavesFocusWhereItIs()
            )
        }
    }
}

/**
 * For a chip beside a text field. On a Mac a click takes the focus, and Enter and Space would then
 * press the chip again instead of going on with the text.
 */
internal fun Modifier.leavesFocusWhereItIs(): Modifier = focusProperties { canFocus = false }
