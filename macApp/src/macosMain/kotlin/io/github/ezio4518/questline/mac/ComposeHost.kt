/*
 * Copyright 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
import androidx.compose.ui.input.pointer.PointerIcon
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
import platform.AppKit.NSCursor
import platform.AppKit.NSEvent
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSEventModifierFlagOption
import platform.AppKit.NSEventModifierFlagShift
import platform.AppKit.NSEventTypeKeyDown
import platform.AppKit.NSTrackingActiveAlways
import platform.AppKit.NSTrackingArea
import platform.AppKit.NSTrackingInVisibleRect
import platform.AppKit.NSTrackingMouseEnteredAndExited
import platform.AppKit.NSTrackingMouseMoved
import platform.AppKit.NSView
import platform.AppKit.NSWindow
import platform.Foundation.NSRect

const val ESCAPE_KEY: UShort = 53u

/**
 * Compose as the content of a window of AppKit. What it doesn't paint is clear.
 *
 * Compose has a window for the Mac, but it always has a title bar, a white background and the
 * sharpness of the display on which it started. This is a smaller version of its
 * `ComposeWindow.macos.kt`, changed for Questline.
 *
 * @param window has to be there first, or the layer has nothing to draw on.
 * @param takesFirstClick whether a click counts that brings the app to the front.
 * @param onKey gets each pressed key that nothing in the content used, and says whether it did.
 */
class ComposeHost(
    window: NSWindow,
    private val takesFirstClick: Boolean,
    private val onKey: (NSEvent) -> Boolean = { false },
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
            override val hapticFeedback get() = TrackpadTicks
            override fun setPointerIcon(pointerIcon: PointerIcon) = pointerIcon.toCursor().set()
        },
        invalidateLayout = rendering::onSceneInvalidation,
        invalidateDraw = rendering::onSceneInvalidation
    )

    /** The content rests while nobody can see it. */
    var isShown = false
        set(value) {
            field = value
            owner.lifecycle.handleLifecycleEvent(
                if (value) Lifecycle.Event.ON_RESUME else Lifecycle.Event.ON_STOP
            )
        }

    /** Whether the keys are for this window. */
    var isFocused: Boolean by info::isWindowFocused

    init {
        val view = View(window.contentView!!.bounds)
        window.contentView = view
        window.makeFirstResponder(view)
        layer.renderDelegate = object : SkikoRenderDelegate {
            override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) =
                render(canvas, IntSize(width, height), nanoTime)
        }
        layer.attachTo(view)
        scene.setContent(content = content)
        owner.enableSavedStateHandles()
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
        override var isWindowFocused by mutableStateOf(false)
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
        private var pressed = PointerButton.Primary

        override fun wantsUpdateLayer() = true
        override fun acceptsFirstResponder() = true

        override fun acceptsFirstMouse(event: NSEvent?) = takesFirstClick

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
            // Control-click is a right click on a Mac, and AppKit leaves that to the view.
            val hasControl = event.modifierFlags and NSEventModifierFlagControl != 0uL
            pressed = if (hasControl) PointerButton.Secondary else PointerButton.Primary
            send(event, PointerEventType.Press, pressed)
        }

        override fun mouseUp(event: NSEvent) = send(event, PointerEventType.Release, pressed)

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

private fun PointerIcon.toCursor(): NSCursor = when (this) {
    PointerIcon.Text -> NSCursor.IBeamCursor
    PointerIcon.Hand -> NSCursor.pointingHandCursor
    else -> NSCursor.arrowCursor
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
