package io.github.ezio4518.questline.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import io.github.ezio4518.questline.core.model.HandleColor
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.feature.panel.PanelState

private const val OPAQUE = 255
private const val PERCENT = 100
private const val LOOK_AGAIN_MS = 300L

/**
 * The strip at the edge. The finger moves the panel through it, also when it has left the strip,
 * because Android keeps sending a touch to the view that it started on.
 */
@SuppressLint("ViewConstructor")
internal class HandleView(
    context: Context,
    private val panel: PanelState,
    panelWidth: () -> Float,
    private val onWindowChange: () -> Unit
) : View(context) {
    /** Read each time, because the user can change the size of everything on the screen. */
    private val density get() = resources.displayMetrics.density
    private val manager = context.getSystemService(WindowManager::class.java)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var settings = PanelSettings()
    private var isFullScreen = false
    private val keyboard: KeyboardWatch = KeyboardWatch(
        heightInMetrics = ::keyboardInMetrics,
        lookLater = { postDelayed(nextLook, LOOK_AGAIN_MS) },
        stopLooking = { removeCallbacks(nextLook) },
        onChange = {
            updateHidden()
            onWindowChange()
        }
    )
    private val nextLook: Runnable = Runnable { keyboard.look() }
    private val touch = HandleTouch(context, panel, panelWidth)

    init {
        contentDescription = PanelTexts.OPEN_PANEL
        // For TalkBack. A tap of a finger is too easily an accident at the edge.
        setOnClickListener { panel.open() }
    }

    /** The window has to stay, because only its insets say when the full screen ends. */
    var isHidden = false
        private set

    /** Whether the window has to ask Android for the insets of the keyboard. */
    val needsKeyboardInsets: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && keyboard.needsInsets

    /** How much of the screen the keyboard covers, from the bottom and in pixels. */
    val keyboardHeight: Int get() = keyboard.height

    /** The caller places the window anew. */
    fun show(settings: PanelSettings, accent: Int) {
        this.settings = settings
        paint.color = when (settings.handle.color) {
            HandleColor.ACCENT -> accent
            HandleColor.WHITE -> Color.WHITE
            HandleColor.GREY -> Color.GRAY
        }
        paint.alpha = settings.handle.opacity * OPAQUE / PERCENT
        updateHidden()
        invalidate()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            keyboard.onInsets(insets.isVisible(WindowInsets.Type.ime()))
            isFullScreen = !insets.isVisible(WindowInsets.Type.statusBars())
            if (updateHidden()) onWindowChange()
        }
        return super.onApplyWindowInsets(insets)
    }

    /** @return whether that changed anything. */
    private fun updateHidden(): Boolean {
        val isBelowTyping = settings.hideWithKeyboard && keyboard.isOpen
        val isBelowFullScreen = settings.hideInFullScreen && isFullScreen
        val hides = isBelowTyping || isBelowFullScreen
        return (hides != isHidden).also { isHidden = hides }
    }

    private fun keyboardInMetrics(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        manager.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.ime()).bottom
    } else {
        0
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        if (screenState == SCREEN_STATE_OFF) keyboard.pause() else keyboard.resume()
    }

    override fun onDetachedFromWindow() {
        keyboard.stop()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // Without it, a swipe from the edge is the Back gesture.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
        }
    }

    override fun onDraw(canvas: Canvas) {
        val visible = settings.handle.visibleWidth * density
        val left = if (settings.handle.side == PanelSide.LEFT) 0f else width - visible
        canvas.drawRoundRect(
            left,
            0f,
            left + visible,
            height.toFloat(),
            visible,
            visible,
            paint
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        touch.onEvent(event, settings.handle.side)
        return true
    }
}
