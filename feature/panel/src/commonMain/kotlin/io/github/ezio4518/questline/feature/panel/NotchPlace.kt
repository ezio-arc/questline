package io.github.ezio4518.questline.feature.panel

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** The open panel. A window for it needs the same size. */
val NOTCH_PANEL = DpSize(720.dp, 372.dp)

/** What is seen on each side of the closed notch. */
val NOTCH_EAR = 95.dp

/** The rounded inner corner between the top of the screen and the side of the open panel. */
internal val SHOULDER = 28.dp
private val CLOSED_SHOULDER = 6.dp
private val CORNER = 32.dp
private val CLOSED_CORNER = 12.dp

/**
 * Where the panel comes from.
 *
 * @property notch the size of the notch, or null on a display without one. There the panel is a
 * card of its own, and nothing is seen of it while it is closed.
 * @property reducesMotion the user asked their Mac for less movement, so nothing grows.
 */
data class NotchPlace(val notch: DpSize?, val reducesMotion: Boolean = false)

/**
 * The outline of the panel at one moment, hanging from the middle of the top.
 *
 * @param closed the size with [openness] 0.
 */
internal class NotchShape(
    private val closed: DpSize,
    private val hangs: Boolean,
    private val openness: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline = with(density) {
        val width = lerp(closed.width.toPx(), size.width, openness)
        val height = lerp(closed.height.toPx(), size.height, openness)
        val corner = lerp(CLOSED_CORNER.toPx(), CORNER.toPx(), openness)
        val shoulder = if (hangs) lerp(CLOSED_SHOULDER.toPx(), SHOULDER.toPx(), openness) else 0f
        val left = (size.width - width) / 2
        val box = Rect(left, 0f, left + width, height)
        Outline.Generic(if (hangs) hanging(box, shoulder, corner) else card(box, corner))
    }

    private fun hanging(box: Rect, shoulder: Float, corner: Float) = Path().apply {
        val left = box.left + shoulder
        val right = box.right - shoulder
        moveTo(box.left, box.top)
        quadraticTo(left, box.top, left, box.top + shoulder)
        lineTo(left, box.bottom - corner)
        quadraticTo(left, box.bottom, left + corner, box.bottom)
        lineTo(right - corner, box.bottom)
        quadraticTo(right, box.bottom, right, box.bottom - corner)
        lineTo(right, box.top + shoulder)
        quadraticTo(right, box.top, box.right, box.top)
        close()
    }

    private fun card(box: Rect, corner: Float) = Path().apply {
        addRoundRect(
            RoundRect(
                box,
                CornerRadius(corner)
            )
        )
    }
}
