@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.panel.NOTCH_EAR
import io.github.ezio4518.questline.feature.panel.NotchIntent
import io.github.ezio4518.questline.feature.panel.NotchPlace
import io.github.ezio4518.questline.feature.panel.PanelState
import io.github.ezio4518.questline.feature.panel.Pointer
import kotlin.time.TimeSource
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AppKit.NSEvent
import platform.AppKit.NSEventMaskLeftMouseDown
import platform.AppKit.NSEventMaskLeftMouseDragged
import platform.AppKit.NSEventMaskLeftMouseUp
import platform.AppKit.NSEventMaskMouseMoved
import platform.AppKit.NSEventMaskRightMouseDown
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl

/** A hand is never exact. */
private const val EDGE = 10.0

/**
 * Opens and closes the panel at the notch, and decides on which display it is.
 *
 * @param scope of the main thread.
 * @param isAsked a question covers the panel.
 * @param isAsking it is one whose answer would get lost, and that [stopAsking] can close.
 * @param onLook the user opens the panel.
 */
class NotchController(
    private val scope: CoroutineScope,
    private val displays: Displays,
    private val isAsked: () -> Boolean,
    private val isAsking: () -> Boolean,
    private val stopAsking: () -> Unit,
    onLook: () -> Unit,
    content: @Composable (NotchController, NotchPlace) -> Unit
) {
    val state = PanelState(onShownChange = { if (!it) rest() }, onOpen = onLook)

    /** Whether something is seen beside the closed notch. */
    var hasEars = false

    /** Whether the notch is there while an app has its display for itself. */
    var opensInFullScreen = false
        set(value) {
            field = value
            rest()
        }

    private val start = TimeSource.Monotonic.markNow()
    private var intent: NotchIntent = NotchIntent.Closed()
    private var nextLook: Job? = null
    private var isStarted = false

    private val window = NotchWindow(::onKey) { content(this, it) }

    fun start() {
        isStarted = true
        val moves = NSEventMaskMouseMoved or NSEventMaskLeftMouseDragged or NSEventMaskLeftMouseUp
        val presses = NSEventMaskLeftMouseDown or NSEventMaskRightMouseDown
        // The global ones hear of the other apps, and the local one of our own window.
        NSEvent.addGlobalMonitorForEventsMatchingMask(moves) { look() }
        NSEvent.addGlobalMonitorForEventsMatchingMask(presses) { onPressElsewhere() }
        NSEvent.addLocalMonitorForEventsMatchingMask(moves) { event ->
            look()
            event
        }
        displays.watch(
            scope = scope,
            onChange = ::close,
            onSpaceChange = { if (state.openness == 0f) rest() }
        )
    }

    /** For the shortcut. It only takes the keys when the pointer has opened the panel already. */
    fun toggle() = if (intent is NotchIntent.Open && window.hasKeys) close() else show()

    /** Opens the panel for the keyboard, on the display with the pointer. */
    fun show() {
        if (intent !is NotchIntent.Open) {
            val (x, y) = pointer()
            open(displays.at(x, y), wasInside = false)
        }
        window.takeKeys()
    }

    /** Opens the panel to type a new task, which may be [filled] in already. */
    fun add(filled: QuickAddInput? = null) {
        show()
        if (isAsked()) return
        // What the user typed by hand stays. A message that was filled in before makes way.
        val typed = state.draft?.takeIf { !it.isBlank && !it.isFilled }
        state.draft = typed ?: filled ?: state.draft ?: QuickAddInput()
    }

    private fun open(display: Display?, wasInside: Boolean) {
        if (display == null) return
        intent = NotchIntent.Open(wasInside)
        window.show(display)
        window.use()
        state.open()
    }

    /** The pointer may still be in the notch. It has to leave before that opens it again. */
    fun close() {
        if (intent !is NotchIntent.Open) return
        intent = NotchIntent.Closed(isBlocked = true)
        hide()
    }

    private fun hide() {
        nextLook?.cancel()
        window.stopUse()
        state.close()
    }

    /** Back to what is seen while nothing is open. */
    private fun rest() {
        if (intent is NotchIntent.Open) return
        val home = displays.home
        if (home == null || isAway) window.hide() else window.show(home)
    }

    private val isAway get() = displays.isHomeFullScreen && !opensInFullScreen

    /** Asks again what the pointer means, because something around it has changed. */
    fun look() {
        // The content can already ask while the window is still being made.
        if (!isStarted) return
        val before = intent
        val isBusy = isAsking() || state.draft?.isBlank == false
        val after = before.next(pointerIn(hoverArea, window.area), start.elapsedNow(), isBusy)
        intent = after
        if (after is NotchIntent.Open && before is NotchIntent.Closed) {
            open(displays.home, wasInside = true)
        } else if (after is NotchIntent.Closed && before is NotchIntent.Open) {
            hide()
        } else if (after != before) {
            nextLook?.cancel()
            nextLook = after.wait?.let { wait ->
                scope.launch {
                    delay(wait)
                    look()
                }
            }
        }
    }

    /** Where the pointer opens the panel. */
    private val hoverArea: Area?
        get() {
            val ears = if (hasEars) NOTCH_EAR.value.toDouble() else 0.0
            return displays.home?.notch.takeUnless { isAway }?.widerBy(ears)
        }

    private fun onPressElsewhere() {
        if (intent is NotchIntent.Open) {
            close()
        } else if (pointerIn(hoverArea, window.area).inNotch) {
            open(displays.home, wasInside = true)
            window.takeKeys()
        }
    }

    private fun onKey(event: NSEvent): Boolean {
        if (event.keyCode != ESCAPE_KEY) return !isAsked() && state.type(event.typedText())
        // Closes only what is on top.
        when {
            isAsking() -> stopAsking()
            isAsked() || state.draft == null -> close()
            else -> state.draft = null
        }
        return true
    }
}

private fun pointer(): Pair<Double, Double> = NSEvent.mouseLocation.useContents { x to y }

private fun pointerIn(notch: Area?, panel: Area?): Pointer {
    val (x, y) = pointer()
    return Pointer(
        inNotch = notch?.contains(x, y) == true,
        inPanel = panel?.grownBy(EDGE)?.contains(x, y) == true,
        isPressed = NSEvent.pressedMouseButtons.toInt() != 0
    )
}

/** Empty for shortcuts and for keys like the arrows. */
private fun NSEvent.typedText(): String {
    val shortcut = NSEventModifierFlagCommand or NSEventModifierFlagControl
    if (modifierFlags and shortcut != 0uL) return ""
    return characters.orEmpty().filterNot { it.isISOControl() || it.isFunctionKey() }
}

/** macOS gives arrows and the like a place in the private part of Unicode. */
private fun Char.isFunctionKey() = this in '\uF700'..'\uF8FF'
