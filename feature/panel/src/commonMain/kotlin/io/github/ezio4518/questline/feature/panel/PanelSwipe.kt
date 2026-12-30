package io.github.ezio4518.questline.feature.panel

import io.github.ezio4518.questline.core.model.PanelSide

/** A swipe at the edge goes on by itself after this many dp. */
const val SWIPE_DP = 24

/** Dp per second. A throw this fast counts more than the way. */
const val THROW_DP = 400

/** 1 when the way out is to the right. */
internal val PanelSide.outward: Int get() = if (this == PanelSide.RIGHT) 1 else -1

/** What a finger on the open panel means. All lengths are in pixels. */
internal class PanelSwipe(
    private val side: PanelSide,
    private val panelWidth: Float,
    density: Float
) {
    private val commit = SWIPE_DP * density
    private val fast = THROW_DP * density

    /** How far the panel is out after the finger went [toTheRight]. */
    fun opennessAfter(toTheRight: Float, openness: Float): Float =
        openness - side.outward * toTheRight / panelWidth

    fun closesAt(openness: Float, speedToTheRight: Float): Boolean {
        val speed = side.outward * speedToTheRight
        val way = (1 - openness) * panelWidth
        return speed > fast || way >= commit && speed > -fast
    }
}
