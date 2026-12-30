package io.github.ezio4518.questline.panel

import kotlin.math.abs

/**
 * What a finger on the handle means. All lengths are in pixels.
 *
 * @param slop a shorter way is only a touch.
 * @param commit from here on the panel opens when the finger lets go.
 * @param fast a throw back to the edge that is faster than this closes it again, in pixels a second.
 */
internal class HandlePull(
    private val slop: Float,
    private val commit: Float,
    private val panelWidth: Float,
    private val fast: Float
) {
    /** Null until the finger went far enough to tell. A scroll stays one until the finger is up. */
    private var isPull: Boolean? = null

    /**
     * How far the panel is out after the finger went [inward] and [along] the edge from where it came
     * down, or null while it doesn't pull.
     */
    fun opennessAt(inward: Float, along: Float): Float? {
        if (isPull == null && maxOf(inward, abs(along)) > slop) isPull = inward > abs(along)
        return if (isPull == true) inward / panelWidth else null
    }

    /** Null when the panel never moved. */
    fun opensAt(inward: Float, inwardSpeed: Float): Boolean? =
        if (isPull == true) inward >= commit && inwardSpeed > -fast else null
}
