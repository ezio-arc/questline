package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Lets something else than the three dots open the menu. */
@Stable
class RowMenuState {
    var isOpen by mutableStateOf(false)
}
