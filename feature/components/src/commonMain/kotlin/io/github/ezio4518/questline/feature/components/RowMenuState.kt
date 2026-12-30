package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates

/** Lets something else than the three dots open the menu. */
@Stable
class RowMenuState {
    var isOpen by mutableStateOf(false)
        private set

    /** From the lower left corner of the three dots, where a menu opens by itself. */
    internal var offset by mutableStateOf(Offset.Zero)
        private set
    internal var dots: LayoutCoordinates? = null
    internal var row: LayoutCoordinates? = null

    internal fun open() {
        offset = Offset.Zero
        isOpen = true
    }

    /** Opens at a [point] of the row. */
    internal fun openAt(point: Offset) {
        open()
        val dots = dots?.takeIf { it.isAttached } ?: return
        val row = row?.takeIf { it.isAttached } ?: return
        offset = dots.localPositionOf(row, point) - Offset(0f, dots.size.height.toFloat())
    }

    internal fun close() {
        isOpen = false
    }
}
