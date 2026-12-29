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
 * @param isAsking a question is open, whose answer would get lost.
 * @param stopAsking closes that question without an answer.
 * @param onLook the user opens the panel.
 */
class NotchController(
    private val scope: CoroutineScope,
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

    private val displays = Displays(scope)
    private val window = pointer().let { (x, y) ->
        NotchWindow(displays.home ?: displays.at(x, y), ::onKey) { content(this, it) }
    }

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
            onChange = { if (intent is NotchIntent.Open) close() },
            onSpaceChange = { if (state.openness == 0f) rest() }
        )
    }

    /** For the shortcut and the menu, which work on every display. */
    fun toggle() {
        if (intent is NotchIntent.Open) {
            close()
        } else {
            val (x, y) = pointer()
            open(displays.at(x, y), wasInside = false)
            window.takeKeys()
        }
    }

    /** Opens the panel to type a new task, which may be [filled] in already. */
    fun add(filled: QuickAddInput? = null) {
        if (intent !is NotchIntent.Open) toggle()
        if (isAsking()) return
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
        val after = before.next(whereIsThePointer(), start.elapsedNow(), isBusy)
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

    private fun whereIsThePointer(): Pointer {
        val (x, y) = pointer()
        val notch = displays.home?.notch.takeUnless { isAway }
        val ears = if (hasEars) NOTCH_EAR.value.toDouble() else 0.0
        return Pointer(
            inNotch = notch?.widerBy(ears)?.contains(x, y) == true,
            inPanel = window.area.grownBy(EDGE).contains(x, y),
            isPressed = NSEvent.pressedMouseButtons.toInt() != 0
        )
    }

    private fun onPressElsewhere() {
        if (intent is NotchIntent.Open) {
            close()
        } else if (whereIsThePointer().inNotch) {
            open(displays.home, wasInside = true)
        }
    }

    private fun onKey(event: NSEvent): Boolean {
        val typed = event.typedText()
        if (event.keyCode == ESCAPE_KEY) {
            // Closes only what is on top.
            when {
                isAsking() -> stopAsking()
                state.draft != null -> state.draft = null
                else -> close()
            }
        } else if (typed.isNotBlank() && !isAsking()) {
            // The next letters can come before the text field is there.
            state.draft = (state.draft ?: QuickAddInput()).let { it.edited(it.text + typed) }
        } else {
            return false
        }
        return true
    }
}

private fun pointer(): Pair<Double, Double> = NSEvent.mouseLocation.useContents { x to y }

/** Empty for shortcuts and for keys like the arrows. */
private fun NSEvent.typedText(): String {
    val shortcut = NSEventModifierFlagCommand or NSEventModifierFlagControl
    if (modifierFlags and shortcut != 0uL) return ""
    return characters.orEmpty().filterNot { it.isISOControl() || it.isFunctionKey() }
}

/** macOS gives arrows and the like a place in the private part of Unicode. */
private fun Char.isFunctionKey() = this in '\uF700'..'\uF8FF'
