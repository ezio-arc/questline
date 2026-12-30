package io.github.ezio4518.questline.panel

import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.feature.panel.PanelState
import io.github.ezio4518.questline.feature.panel.SWIPE_DP
import io.github.ezio4518.questline.feature.panel.THROW_DP

private const val A_SECOND = 1000

/** Moves [panel] with the finger that came down on the handle. */
internal class HandleTouch(
    private val context: Context,
    private val panel: PanelState,
    private val panelWidth: () -> Float
) {
    private var side = PanelSide.RIGHT
    private var pull: HandlePull? = null
    private var speed: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f

    fun onEvent(event: MotionEvent, side: PanelSide) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) start(event, side)
        speed?.addMovement(event)
        // The window stays where it is, so the numbers of the screen tell the way of the finger.
        val inward = inward(event.rawX - downX)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE ->
                pull?.opennessAt(inward, along = event.rawY - downY)?.let(panel::pull)

            MotionEvent.ACTION_UP -> end(inward)
            MotionEvent.ACTION_CANCEL -> end(inward = 0f)
        }
    }

    private fun inward(toTheRight: Float) = if (side == PanelSide.LEFT) toTheRight else -toTheRight

    private fun start(event: MotionEvent, side: PanelSide) {
        this.side = side
        downX = event.rawX
        downY = event.rawY
        speed = VelocityTracker.obtain()
        val density = context.resources.displayMetrics.density
        pull = HandlePull(
            slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
            commit = SWIPE_DP * density,
            panelWidth = panelWidth(),
            fast = THROW_DP * density
        )
    }

    private fun end(inward: Float) {
        speed?.computeCurrentVelocity(A_SECOND)
        when (pull?.opensAt(inward, inwardSpeed = inward(speed?.xVelocity ?: 0f))) {
            true -> panel.open()
            false -> panel.close()
            null -> Unit
        }
        speed?.recycle()
        speed = null
        pull = null
    }
}
