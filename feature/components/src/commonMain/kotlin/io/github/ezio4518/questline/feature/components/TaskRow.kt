package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.minutesText
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.theme.mainRow

/**
 * One task. The app and the edge panel show the same row. A pull to the side, the menu and TalkBack
 * offer the same actions.
 *
 * @param drag for a row that can be dragged to another place.
 * @param moves the steps that the menu and TalkBack offer in place of that drag.
 */
@Composable
fun TaskRow(
    task: TaskRowState,
    onAction: (TaskAction) -> Unit,
    modifier: Modifier = Modifier,
    drag: RowDrag? = null,
    moves: List<TaskAction.Move> = emptyList()
) {
    val signals = QuestlineTheme.signals
    val cheers = LocalCheers.current
    val act = { action: TaskAction ->
        cheers?.prepareFor(action)
        onAction(action)
    }
    // A pointer drags the row to another place, and has a button for each side.
    val isForFingers = LocalRowCursor.current == null
    val right = task.swipeRight.takeIf { isForFingers }
    val left = task.swipeLeft.takeIf { isForFingers }
    SwipeRow(
        toRight = right?.let {
            val icon =
                if (it is TaskAction.PlanToday) QuestlineIcons.Forward else QuestlineIcons.Check
            SwipeSide(icon, signals.done, signals.doneContainer) { act(it) }
        },
        toLeft = left?.let {
            SwipeSide(QuestlineIcons.Forward, signals.push, signals.pushContainer) { act(it) }
        },
        modifier = modifier
    ) {
        RowSurface(task, act, drag, moves)
    }
}

@Composable
private fun RowSurface(
    task: TaskRowState,
    onAction: (TaskAction) -> Unit,
    drag: RowDrag?,
    moves: List<TaskAction.Move>
) {
    val colors = MaterialTheme.colorScheme
    val words = QuestlineTheme.words
    val isMain = task.tier == Tier.MAIN && !task.isDone
    val open = TaskAction.Open(task.id)
    val cursor = LocalRowCursor.current
    val isAtCursor by remember(cursor, task.id) { derivedStateOf { cursor?.task == task.id } }
    val touches = remember { MutableInteractionSource() }
    val isHovered by touches.collectIsHoveredAsState()
    val menu = remember { RowMenuState() }
    val checkbox = rememberCheckbox(task.id)
    val isLifted = drag?.isLifted == true
    val rowColor = if (isMain) colors.mainRow else colors.surfaceContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = rowColor,
        shadowElevation = if (isLifted) 8.dp else 0.dp,
        border = if (isAtCursor) BorderStroke(2.dp, colors.primary) else null
    ) {
        Row(
            // One stop for TalkBack: the title, the badges, the checkbox and the menu together.
            modifier = Modifier
                .speaksFor(task, words, listOf(open) + task.menu(moves), onAction)
                // For TalkBack the tap stays the checkbox, because the semantics above win.
                .clickable(touches, LocalIndication.current) { onAction(open) }
                .then(cursor?.let { Modifier.follow(it, task.id, menu) } ?: Modifier)
                .then(drag?.handle ?: Modifier)
                .heightIn(min = rowHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DoneCheckbox(
                done = task.isDone,
                outline = if (isMain) colors.primary else colors.outline,
                onDoneChange = { onAction(TaskAction.ChangeDone(task.id, it)) },
                modifier = Modifier.onPlaced { checkbox.coordinates = it },
                // The end of a hold is no tap.
                enabled = !isLifted
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                // The end of a hold is no tap on a link either.
                RowTexts(task, opensLinks = !isLifted, Modifier.fillMaxWidth())
                val push = task.swipeLeft
                // Above the texts, because less room for them could make the row higher.
                if (cursor != null && isHovered && push != null) {
                    PushButton(rowColor) { onAction(push) }
                }
            }
            TaskMenu(
                task = task,
                onAction = onAction,
                state = menu,
                offersDetails = hasLinks(task.title),
                moves = moves
            )
        }
    }
}

@Composable
private fun RowTexts(task: TaskRowState, opensLinks: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = withLinks(task.title, isCrossedOut = task.isDone, opens = opensLinks),
            color = if (task.isDone) colors.onSurfaceVariant else colors.onSurface,
            textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            style = MaterialTheme.typography.bodyLarge
        )
        TaskBadges(task, showsTier = task.place == Place.UPCOMING || task.place == Place.VAULT)
    }
}

/** Shows up below the pointer. The row offers the same to a screen reader. */
@Composable
private fun PushButton(background: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(touchTarget)
            .background(background)
            .clip(CircleShape)
            .clearAndSetSemantics {}
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = QuestlineIcons.Forward,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = QuestlineTheme.signals.push
        )
    }
}

/** Brings [cursor] to the row that is pressed. A right click opens [menu] at the pointer. */
private fun Modifier.follow(cursor: RowCursor, task: TaskId, menu: RowMenuState) =
    onPlaced { menu.row = it }.pointerInput(cursor, task) {
        awaitPointerEventScope {
            while (true) {
                // Before the row itself gets it, because it takes any button for a click.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Press) continue
                cursor.goTo(task)
                if (event.buttons.isSecondaryPressed) {
                    menu.openAt(event.changes.first().position)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }

private fun Modifier.speaksFor(
    task: TaskRowState,
    words: Words,
    actions: List<TaskAction>,
    onAction: (TaskAction) -> Unit
) = semantics(mergeDescendants = true) {
    role = Role.Checkbox
    toggleableState = ToggleableState(task.isDone)
    onClick {
        onAction(TaskAction.ChangeDone(task.id, !task.isDone))
        true
    }
    customActions = actions.map { action ->
        CustomAccessibilityAction(words.label(action)) {
            onAction(action)
            true
        }
    }
}

/** A circle of 26 dp that answers to a finger around it. The row around it speaks for it. */
@Composable
private fun DoneCheckbox(
    done: Boolean,
    outline: Color,
    onDoneChange: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val signals = QuestlineTheme.signals
    Box(
        modifier = modifier
            .size(touchTarget)
            .clip(CircleShape)
            .clearAndSetSemantics {}
            .toggleable(done, enabled, Role.Checkbox, onValueChange = onDoneChange),
        contentAlignment = Alignment.Center
    ) {
        val circle = Modifier.size(26.dp)
        if (done) {
            Icon(
                imageVector = QuestlineIcons.Check,
                contentDescription = null,
                modifier = circle.background(signals.done, CircleShape).padding(Spacing.xs),
                tint = signals.onDone
            )
        } else {
            Box(circle.border(2.dp, outline, CircleShape))
        }
    }
}

/**
 * What is special about a task, at a glance. It draws nothing for a plain one.
 *
 * @param showsTier for a list without a heading that says it.
 */
@Composable
fun TaskBadges(task: TaskRowState, modifier: Modifier = Modifier, showsTier: Boolean = false) {
    if (!task.hasBadges && !showsTier) return
    val words = QuestlineTheme.words
    val signals = QuestlineTheme.signals
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (task.outcome != null) {
            Badge(
                text = words.outcome(task.outcome),
                color = signals.done,
                background = signals.doneContainer
            )
        } else {
            if (showsTier) Badge(words.tier(task.tier))
            if (task.pushCount > 0) {
                val spoken = words.pushedTimes(task.pushCount)
                Badge(
                    text = "↻${task.pushCount} ${words.pushBadge(task.pushCount)}",
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                    color = signals.push,
                    background = signals.pushContainer
                )
            }
            if (task.overdue) OverdueTag()
            task.reminderTime?.let {
                Badge(it.text(QuestlineTheme.clock), icon = QuestlineIcons.Schedule)
            }
            task.estimateMin?.let { Badge(minutesText(it)) }
        }
        task.area?.let { Badge(it.text) }
    }
}

@Preview
@Composable
private fun TaskRowPreview() {
    QuestlineTheme {
        TaskRow(
            task = TaskRowState(
                id = TaskId("preview"),
                title = "Submit visa form",
                tier = Tier.MAIN,
                pushCount = 2,
                overdue = true
            ),
            onAction = {}
        )
    }
}
