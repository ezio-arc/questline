package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * The three dots at the end of a row.
 *
 * @param description what TalkBack says. Without one it doesn't stop here, which fits a row that
 * offers the same actions itself.
 */
@Composable
internal fun RowMenu(
    items: List<RowMenuItem>,
    description: String?,
    modifier: Modifier = Modifier,
    state: RowMenuState = remember { RowMenuState() }
) {
    val isResting = LocalRowCursor.current?.isListening == false
    // A menu is a layer of its own, so it would stay above a panel that closes.
    LaunchedEffect(isResting) { if (isResting) state.close() }
    Box(modifier.onPlaced { state.dots = it }) {
        Box(
            modifier = Modifier
                .size(touchTarget)
                .clip(CircleShape)
                .then(if (description == null) Modifier.clearAndSetSemantics {} else Modifier)
                .clickable(role = Role.Button, onClick = state::open),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = QuestlineIcons.More,
                contentDescription = description,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = state.isOpen,
            onDismissRequest = state::close,
            offset = with(LocalDensity.current) {
                DpOffset(state.offset.x.toDp(), state.offset.y.toDp())
            }
        ) {
            for (item in items) {
                DropdownMenuItem(
                    text = { Text(item.text) },
                    onClick = {
                        state.close()
                        item.onClick()
                    },
                    leadingIcon = { Icon(item.icon, contentDescription = null) }
                )
            }
        }
    }
}
