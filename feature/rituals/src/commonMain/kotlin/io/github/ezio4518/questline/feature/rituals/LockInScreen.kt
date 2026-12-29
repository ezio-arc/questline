package io.github.ezio4518.questline.feature.rituals

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.freeTimeText
import io.github.ezio4518.questline.core.words.longText
import io.github.ezio4518.questline.core.words.plannedTimeText
import io.github.ezio4518.questline.feature.components.CalendarNotice
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.MeetingRow
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.QuickAdder
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TriageChoice
import io.github.ezio4518.questline.feature.components.TriageRow
import io.github.ezio4518.questline.feature.components.rememberSectionDrag
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.tierList

/** Decide on what yesterday left, put the day in order, and go. */
@Composable
fun LockInScreen(
    state: LockInState,
    onAction: (TaskAction) -> Unit,
    onAdd: (typed: QuickAdd, onFail: () -> Unit) -> Unit,
    onKeep: (TaskId) -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit,
    meetingActions: MeetingActions,
    onCalendarFix: (CalendarProblem) -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    val words = QuestlineTheme.words
    val listState = rememberLazyListState()
    val drag = rememberSectionDrag(state.tiers, listState) { task, tier, below ->
        onAction(TaskAction.Move(task.id, tier, below?.id))
        true
    }
    val planned = plannedTimeText(state.plannedMin).takeIf { state.plannedMin > 0 }
    RitualFrame(
        title = words.rituals.name(Ritual.LOCK_IN),
        detail = listOfNotNull(state.day.date.longText(), planned, state.free?.let(::freeTimeText))
            .joinToString(" · "),
        finish = words.rituals.lockInDone,
        onFinish = onFinish,
        onClose = onClose,
        messageBar = messageBar,
        modifier = modifier,
        listState = listState,
        aboveFinish = {
            // As wide as the button below it.
            QuickAdder(state.day, onAdd, Modifier.padding(horizontal = Spacing.xl - Spacing.l))
        },
        rows = remember(state) { state.tiers.flatMap { it.tasks } },
        onAction = onAction
    ) {
        state.stackedCap?.let {
            item(key = "stacked", contentType = "stacked") {
                Notice(
                    text = words.stacked(it),
                    icon = QuestlineIcons.Warning,
                    modifier = Modifier.animateItem().padding(top = Spacing.m)
                )
            }
        }
        if (state.carried.isNotEmpty()) {
            heading("carried", words.rituals.carriedOver)
            items(state.carried, { "carried ${it.id.value}" }, { "triage" }) { task ->
                TriageRow(
                    task = task,
                    choices = listOfNotNull(
                        TriageChoice(words.keep) { onKeep(task.id) },
                        TriageChoice(words.tier(Tier.SIDE)) {
                            onAction(TaskAction.Move(task.id, Tier.SIDE))
                        }.takeIf { task.tier == Tier.MAIN },
                        TriageChoice(words.vault) { onAction(TaskAction.SendToVault(task.id)) }
                    ),
                    onOpen = { onAction(TaskAction.Open(task.id)) },
                    modifier = Modifier.animateItem().padding(bottom = Spacing.s)
                )
            }
        }
        meetings(state, meetingActions, onCalendarFix)
        for (tier in state.tiers) tierList(tier.key, drag, onAction)
    }
}

private fun LazyListScope.meetings(
    state: LockInState,
    actions: MeetingActions,
    onCalendarFix: (CalendarProblem) -> Unit
) {
    val problem = state.calendarProblem
    if (problem != null) {
        item(key = "calendar", contentType = "calendar") {
            CalendarNotice(problem, { onCalendarFix(problem) }, Modifier.padding(top = Spacing.l))
        }
    }
    val meetings = state.meetings ?: return
    heading(
        key = "meetings",
        text = CalendarTexts.MEETINGS,
        ifEmpty = CalendarTexts.NO_MEETINGS.takeIf { meetings.isEmpty() }
    )
    items(meetings, { "meeting ${it.link}" }, { "meeting" }) { MeetingRow(it, actions) }
}
