package io.github.ezio4518.questline.feature.details

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.ChecklistItemId

/** What the user can do to the checklist. The second value of [onAdd] is called when it fails. */
@Immutable
class StepActions(
    val onAdd: (String, () -> Unit) -> Unit,
    val onTick: (ChecklistItemId, Boolean) -> Unit,
    val onRemove: (ChecklistItemId) -> Unit
)
