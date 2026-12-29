package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.feature.components.QuickAddForm
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.theme.Spacing

/**
 * The quick-add line above the keyboard, which opens with it.
 *
 * @param takesKeyboard turns true each time the user can start to type.
 * @param onLeave a tap beside the form, which is easily an accident.
 */
@Composable
internal fun PanelQuickAdd(
    draft: QuickAddInput,
    today: AppDay,
    onDraftChange: (QuickAddInput?) -> Unit,
    onAdd: (QuickAdd) -> Unit,
    onLeave: () -> Unit,
    takesKeyboard: Boolean,
    modifier: Modifier = Modifier
) {
    PanelSheet(onLeave, modifier) {
        QuickAddForm(
            input = draft,
            today = today,
            onInputChange = onDraftChange,
            onAdd = onAdd,
            onCancel = { onDraftChange(null) },
            modifier = Modifier.padding(vertical = Spacing.l),
            takesKeyboard = takesKeyboard
        )
    }
}
