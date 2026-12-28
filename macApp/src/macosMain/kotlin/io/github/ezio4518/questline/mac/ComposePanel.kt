@file:OptIn(ExperimentalForeignApi::class, InternalComposeUiApi::class)

package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.DefaultArchitectureComponentsOwner
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.SingleComposeSceneRenderingScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.enableSavedStateHandles
import androidx.navigationevent.NavigationEventInput
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoRenderDelegate
import platform.AppKit.NSBackingStoreBuffered
import platform.AppKit.NSColor
import platform.AppKit.NSEvent
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSEventModifierFlagOption
import platform.AppKit.NSEventModifierFlagShift
import platform.AppKit.NSEventTypeKeyDown
import platform.AppKit.NSMainMenuWindowLevel
import platform.AppKit.NSPanel
import platform.AppKit.NSTrackingActiveAlways
import platform.AppKit.NSTrackingArea
import platform.AppKit.NSTrackingInVisibleRect
import platform.AppKit.NSTrackingMouseEnteredAndExited
import platform.AppKit.NSTrackingMouseMoved
import platform.AppKit.NSView
import platform.AppKit.NSWindowCollectionBehaviorCanJoinAllSpaces
import platform.AppKit.NSWindowCollectionBehaviorFullScreenAuxiliary
import platform.AppKit.NSWindowCollectionBehaviorIgnoresCycle
import platform.AppKit.NSWindowCollectionBehaviorStationary
import platform.AppKit.NSWindowStyleMaskBorderless
import platform.AppKit.NSWindowStyleMaskNonactivatingPanel
import platform.Foundation.NSRect

/** Above the menu bar, and above what macOS itself puts there. */
private const val ABOVE_THE_MENU_BAR = 3

const val ESCAPE_KEY: UShort = 53u

/**
 * A clear window with Compose in it, above everything else and in every space. Clicks in it leave
 * the other app in front.
 *
 * Compose has a window for the Mac, but it always has a title bar, a white background and the
 * sharpness of the display on which it started. This is a smaller version of its
 * `ComposeWindow.macos.kt`, which is under the Apache License 2.0.
 *
 * @param onKey gets each pressed key that nothing in the content used, and says whether it did.
 */
class ComposePanel(
    frame: CValue<NSRect>,
    private val onKey: (NSEvent) -> Boolean,
    content: @Composable () -> Unit
) {
    private val layer = SkiaLayer()
    private val owner = DefaultArchitectureComponentsOwner()
    private val recomposer = FrameRecomposer(Dispatchers.Main) { layer.needRender() }
    private val rendering = SingleComposeSceneRenderingScope { layer.needRender() }
    private val info = Info()
    private val escape = Escape().also(owner.navigationEventDispatcher::addInput)

    private val scene = CanvasLayersComposeScene(
        frameRecomposer = recomposer,
        platformContext = object : PlatformContext by PlatformContext.Empty() {
            override val windowInfo get() = info
            override val architectureComponentsOwner get() = owner
            override val isWindowTransparent get() = true
        },
        invalidateLayout = rendering::onSceneInvalidation,
        invalidateDraw = rendering::onSceneInvalidation
    )

    val window: NSPanel = object : NSPanel(
        contentRect = frame,
        styleMask = NSWindowStyleMaskBorderless or NSWindowStyleMaskNonactivatingPanel,
        backing = NSBackingStoreBuffered,
        defer = false
    ) {
        // A window without a title bar gets no keys otherwise. macOS offers them at the start of the
        // app too, and then what the user types for another app would be lost.
        override fun canBecomeKeyWindow() = isInUse
    }

    /** Whether clicks and keys are for this window. They go to what is below it otherwise. */
    var isInUse = false
        set(value) {
            field = value
            window.ignoresMouseEvents = !value
        }

    init {
        window.apply {
            opaque = false
            backgroundColor = NSColor.clearColor
            hasShadow = false
            movable = false
            hidesOnDeactivate = false
            ignoresMouseEvents = true
            releasedWhenClosed = false
            level = NSMainMenuWindowLevel + ABOVE_THE_MENU_BAR
            collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces or
                NSWindowCollectionBehaviorStationary or
                NSWindowCollectionBehaviorFullScreenAuxiliary or
                NSWindowCollectionBehaviorIgnoresCycle
        }
        val view = View(frame)
        window.contentView = view
        window.makeFirstResponder(view)
        layer.renderDelegate = object : SkikoRenderDelegate {
            override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) =
                render(canvas, IntSize(width, height), nanoTime)
        }
        layer.attachTo(view)
        scene.setContent(content = content)
        owner.enableSavedStateHandles()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    private fun render(canvas: Canvas, size: IntSize, nanoTime: Long) {
        // The layer paints white first.
        canvas.clear(Color.TRANSPARENT)
        // Read each time, because the window can move to a display with another sharpness.
        val density = Density(layer.contentScale)
        if (scene.density != density) scene.density = density
        if (scene.size != size) scene.size = size
        info.containerSize = size
        info.containerDpSize =
            DpSize((size.width / density.density).dp, (size.height / density.density).dp)
        with(rendering) { scene.render(recomposer, canvas.asComposeCanvas(), nanoTime) }
    }

    private class Info : WindowInfo {
        override val isWindowFocused = true
        override var containerSize by mutableStateOf(IntSize.Zero)
        override var containerDpSize by mutableStateOf(DpSize.Zero)
    }

    /** Menus don't look at the key. They wait for what is the back gesture on a phone. */
    private class Escape : NavigationEventInput() {
        private var isAwaited = false

        override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
            isAwaited = hasEnabledHandlers
        }

        fun use(event: NSEvent): Boolean {
            val isUsed = isAwaited && event.keyCode == ESCAPE_KEY
            if (isUsed) dispatchOnBackCompleted()
            return isUsed
        }
    }

    // AppKit has a function of its own for each kind of event.
    @Suppress("TooManyFunctions")
    private inner class View(frame: CValue<NSRect>) : NSView(frame) {
        private var tracking: NSTrackingArea? = null

        override fun wantsUpdateLayer() = true
        override fun acceptsFirstResponder() = true

        // Without it, the first click only selects the window.
        override fun acceptsFirstMouse(event: NSEvent?) = true

        override fun updateTrackingAreas() {
            super.updateTrackingAreas()
            tracking?.let(::removeTrackingArea)
            tracking = NSTrackingArea(
                rect = bounds,
                options = NSTrackingActiveAlways or
                    NSTrackingMouseEnteredAndExited or
                    NSTrackingMouseMoved or
                    NSTrackingInVisibleRect,
                owner = this,
                userInfo = null
            ).also(::addTrackingArea)
        }

        override fun mouseDown(event: NSEvent) {
            window?.makeKeyWindow()
            send(event, PointerEventType.Press, PointerButton.Primary)
        }

        override fun mouseUp(event: NSEvent) =
            send(event, PointerEventType.Release, PointerButton.Primary)

        override fun rightMouseDown(event: NSEvent) =
            send(event, PointerEventType.Press, PointerButton.Secondary)

        override fun rightMouseUp(event: NSEvent) =
            send(event, PointerEventType.Release, PointerButton.Secondary)

        override fun mouseMoved(event: NSEvent) = send(event, PointerEventType.Move)
        override fun mouseDragged(event: NSEvent) = send(event, PointerEventType.Move)
        override fun mouseEntered(event: NSEvent) = send(event, PointerEventType.Enter)
        override fun mouseExited(event: NSEvent) = send(event, PointerEventType.Exit)
        override fun scrollWheel(event: NSEvent) = send(event, PointerEventType.Scroll)

        // An unused key goes on to super, which beeps.
        override fun keyDown(event: NSEvent) {
            val isUsed = scene.sendKeyEvent(event.toCompose()) || escape.use(event) || onKey(event)
            if (!isUsed) super.keyDown(event)
        }

        override fun keyUp(event: NSEvent) {
            scene.sendKeyEvent(event.toCompose())
        }

        private fun send(event: NSEvent, type: PointerEventType, button: PointerButton? = null) {
            val height = frame.useContents { size.height }
            val scale = scene.density.density
            // AppKit counts from the bottom and Compose from the top.
            val position = event.locationInWindow.useContents {
                Offset(x.toFloat() * scale, (height - y).toFloat() * scale)
            }
            scene.sendPointerEvent(
                eventType = type,
                position = position,
                scrollDelta = if (type == PointerEventType.Scroll) {
                    Offset(event.deltaX.toFloat(), event.deltaY.toFloat())
                } else {
                    Offset.Zero
                },
                nativeEvent = event,
                button = button
            )
        }
    }
}

private fun NSEvent.toCompose() = KeyEvent(
    key = Key(keyCode.toLong()),
    type = if (type == NSEventTypeKeyDown) KeyEventType.KeyDown else KeyEventType.KeyUp,
    codePoint = characters?.firstOrNull()?.code ?: 0,
    isCtrlPressed = modifierFlags and NSEventModifierFlagControl != 0uL,
    isMetaPressed = modifierFlags and NSEventModifierFlagCommand != 0uL,
    isAltPressed = modifierFlags and NSEventModifierFlagOption != 0uL,
    isShiftPressed = modifierFlags and NSEventModifierFlagShift != 0uL,
    nativeEvent = this
)
