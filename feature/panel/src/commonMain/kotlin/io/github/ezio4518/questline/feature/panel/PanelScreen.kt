package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.longText
import io.github.ezio4518.questline.feature.components.CalendarNotice
import io.github.ezio4518.questline.feature.components.ProgressRing
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.QuickAddBar
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.UpNextChip
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.today.TodayState
import kotlin.math.roundToInt

private const val PART_OF_THE_WINDOW = 0.85f
private val WIDEST = 360.dp
private const val SCRIM = 0.5f
private val CORNER = 24.dp

/** The handle needs it to know how far a finger has to go. */
fun panelWidth(window: Dp): Dp = (window * PART_OF_THE_WINDOW).coerceAtMost(WIDEST)

/**
 * The day at one edge of the screen, above any app.
 *
 * @param openness from 0 for closed to 1 for open. It is read only while drawing and placing, so
 * nothing is composed again while the panel moves.
 * @param side the edge where the handle is.
 * @param today null until the first read is done.
 * @param draft what the user types for a new task, or null while nobody adds one.
 * @param takesKeyboard whether [draft] gets the keyboard.
 * @param visit another number each time the user comes back to the panel.
 * @param onDraftLeave the user tapped beside the form.
 * @param onSwipe gets the openness for where the finger is now. After it, either [onSwipeBack] or
 * [onClose] is called.
 */
@Composable
fun PanelScreen(
    openness: () -> Float,
    side: PanelSide,
    today: TodayState?,
    prompt: Prompt?,
    draft: QuickAddInput?,
    takesKeyboard: Boolean,
    visit: Int,
    onAnswer: (PromptAnswer) -> Unit,
    onDraftChange: (QuickAddInput?) -> Unit,
    onDraftLeave: () -> Unit,
    onAdd: (QuickAdd) -> Unit,
    onAction: (TaskAction) -> Unit,
    onAppOpen: () -> Unit,
    onEventOpen: (EventLink) -> Unit,
    onSwipe: (Float) -> Unit,
    onSwipeBack: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = panelWidth(maxWidth)
        var chosenArea by rememberSaveable { mutableStateOf<Area?>(null) }
        val area = chosenArea.takeIf { today?.isEmpty == false }
        Scrim(openness, onClose)
        Surface(
            modifier = Modifier
                .align(side.alignment)
                .absoluteOffset {
                    IntOffset((side.outward * (1 - openness()) * width.toPx()).roundToInt(), 0)
                }
                .width(width)
                .fillMaxHeight()
                .movedBySwipe(side, width, openness, onSwipe) { closes ->
                    if (closes) onClose() else onSwipeBack()
                }
                .consumeWindowInsets(WindowInsets.safeDrawing.only(side.inner)),
            shape = side.shape,
            color = MaterialTheme.colorScheme.background
        ) {
            if (today != null) {
                Day(
                    today = today,
                    area = area,
                    onAreaChoose = { chosenArea = it },
                    visit = visit,
                    onAction = onAction,
                    onAppOpen = onAppOpen,
                    onEventOpen = onEventOpen,
                    modifier = Modifier.unreadWhile(isCovered = draft != null || prompt != null)
                ) {
                    messageBar()
                    QuickAddBar(
                        onClick = { onDraftChange(QuickAddInput(area = area)) },
                        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m)
                    )
                }
                if (draft != null) {
                    PanelQuickAdd(
                        draft = draft,
                        today = today.date,
                        onDraftChange = onDraftChange,
                        onAdd = onAdd,
                        onLeave = onDraftLeave,
                        takesKeyboard = takesKeyboard
                    )
                }
            }
            if (prompt != null) PanelPrompt(prompt, onAnswer)
        }
    }
}

private val PanelSide.alignment: Alignment
    get() = when (this) {
        PanelSide.LEFT -> AbsoluteAlignment.CenterLeft
        PanelSide.RIGHT -> AbsoluteAlignment.CenterRight
    }

/** The edge of the panel that is in the middle of the screen, where no bar of the system is. */
private val PanelSide.inner: WindowInsetsSides
    get() = when (this) {
        PanelSide.LEFT -> WindowInsetsSides.Right
        PanelSide.RIGHT -> WindowInsetsSides.Left
    }

private val PanelSide.shape: Shape
    get() = when (this) {
        PanelSide.LEFT -> AbsoluteRoundedCornerShape(topRight = CORNER, bottomRight = CORNER)
        PanelSide.RIGHT -> AbsoluteRoundedCornerShape(topLeft = CORNER, bottomLeft = CORNER)
    }

@Composable
private fun Scrim(openness: () -> Float, onClose: () -> Unit) {
    val color = MaterialTheme.colorScheme.scrim
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(color, alpha = SCRIM * openness()) }
            .pointerInput(onClose) { detectTapGestures { onClose() } }
            .semantics {
                contentDescription = PanelTexts.CLOSE_PANEL
                onClick {
                    onClose()
                    true
                }
            }
    )
}

/** A row takes its own swipes. This is for everything around the rows. */
@Composable
private fun Modifier.movedBySwipe(
    side: PanelSide,
    width: Dp,
    openness: () -> Float,
    onMove: (Float) -> Unit,
    onEnd: (closes: Boolean) -> Unit
): Modifier {
    val density = LocalDensity.current
    val swipe = remember(side, width, density) {
        PanelSwipe(side, with(density) { width.toPx() }, density.density)
    }
    return draggable(
        state = rememberDraggableState { onMove(swipe.opennessAfter(it, openness())) },
        orientation = Orientation.Horizontal,
        onDragStopped = { velocity -> onEnd(swipe.closesAt(openness(), velocity)) }
    )
}

@Composable
private fun Day(
    today: TodayState,
    area: Area?,
    onAreaChoose: (Area?) -> Unit,
    visit: Int,
    onAction: (TaskAction) -> Unit,
    onAppOpen: () -> Unit,
    onEventOpen: (EventLink) -> Unit,
    modifier: Modifier = Modifier,
    bottom: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Header(today, onAppOpen)
        DayList(
            today = today,
            area = area,
            onAreaChoose = onAreaChoose,
            onAction = onAction,
            contentPadding = PaddingValues(horizontal = Spacing.l, vertical = Spacing.s),
            modifier = Modifier.weight(1f),
            visit = visit
        ) {
            calendar(today, onAppOpen, onEventOpen)
        }
        bottom()
    }
}

/** Only the app can put a problem right, because the panel can't ask for a permission. */
private fun LazyListScope.calendar(
    today: TodayState,
    onAppOpen: () -> Unit,
    onEventOpen: (EventLink) -> Unit
) {
    today.calendarProblem?.let {
        item(key = "calendar") { CalendarNotice(it, onClick = onAppOpen) }
    }
    today.upNext?.let { item(key = "up next") { UpNextChip(it, onEventOpen) } }
}

@Composable
private fun Header(today: TodayState, onAppOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.l, top = Spacing.m, end = Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = today.date.longText(),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium
        )
        if (today.mainTotal > 0) ProgressRing(today.mainDone, today.mainTotal)
        IconButton(onClick = onAppOpen) {
            Icon(QuestlineIcons.OpenApp, contentDescription = PanelTexts.OPEN_APP)
        }
    }
}
