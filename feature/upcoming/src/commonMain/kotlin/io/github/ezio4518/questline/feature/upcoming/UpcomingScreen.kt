package io.github.ezio4518.questline.feature.upcoming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.dayNameSeenFrom
import io.github.ezio4518.questline.core.words.shortText
import io.github.ezio4518.questline.feature.components.CalendarNotice
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.MeetingRow
import io.github.ezio4518.questline.feature.components.Place
import io.github.ezio4518.questline.feature.components.RowKeys
import io.github.ezio4518.questline.feature.components.ScreenHeader
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.rememberSectionDrag
import io.github.ezio4518.questline.feature.components.section
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.datetime.LocalDate

/** The days after today. */
@Composable
fun UpcomingScreen(
    upcoming: UpcomingState,
    onAction: (TaskAction) -> Unit,
    meetingActions: MeetingActions,
    onCalendarFix: (CalendarProblem) -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    val words = QuestlineTheme.words
    val listState = rememberLazyListState()
    // Inside a day the order comes from the tiers, so only another day counts.
    val days = remember(upcoming) { upcoming.sections() }
    val drag = rememberSectionDrag(days, listState, keepsOrder = false) { task, date, _ ->
        val isOther = days.none { it.key == date && task in it.tasks }
        if (isOther) onAction(TaskAction.PlanFor(task.id, date))
        isOther
    }
    Scaffold(modifier = modifier, snackbarHost = messageBar) { insets ->
        val rows = upcoming.days.flatMap { it.tasks }
        RowKeys(rows, listState, onAction, Modifier.padding(insets)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.l)
            ) {
                item(key = "header", contentType = "header") {
                    ScreenHeader(words.upcoming, detail = words.upcomingDetail)
                }
                upcoming.calendarProblem?.let {
                    item(key = "calendar", contentType = "calendar") {
                        CalendarNotice(it, { onCalendarFix(it) }, Modifier.padding(top = Spacing.l))
                    }
                }
                for (day in days) {
                    val meetings = upcoming.meetings[day.key]
                    section(
                        key = day.key,
                        drag = drag,
                        onAction = onAction,
                        heading = { (date), modifier ->
                            DayHeading(date, upcoming.today, modifier)
                        },
                        // Nobody knows whether a day is empty before its meetings are known.
                        empty = {
                            if (meetings?.isEmpty() ==
                                true
                            ) {
                                Quiet(words.nothingPlanned, it)
                            }
                        },
                        lineAbove = { index ->
                            val meeting = meetings?.getOrNull(index)
                            if (meeting == null) {
                                Quiet(
                                    CalendarTexts.NOT_READ_YET,
                                    Modifier.padding(bottom = Spacing.s)
                                )
                            } else {
                                MeetingRow(meeting, meetingActions)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** The days with their meetings between the heading and the tasks. */
private fun UpcomingState.sections(): List<Section<LocalDate>> = days.map { day ->
    val isTooFar = lastRead != null && day.key > lastRead
    val lines = if (isTooFar) listOf("too far") else meetings[day.key].orEmpty().map { it.link }
    day.copy(linesAbove = lines.map { "${day.key} $it" })
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun DayHeading(date: LocalDate, today: LocalDate, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .padding(top = Spacing.xl, bottom = Spacing.s)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s)
    ) {
        Text(
            text = date.dayNameSeenFrom(today),
            modifier = Modifier.alignByBaseline(),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = date.shortText(today),
            modifier = Modifier.alignByBaseline(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Preview
@Composable
private fun UpcomingPreview() {
    val task =
        TaskRowState(TaskId("a"), "Renew bike insurance", Tier.SIDE, place = Place.UPCOMING)
    val days = listOf(
        Section(LocalDate(2026, 12, 25), listOf(task)),
        Section(LocalDate(2026, 12, 26), emptyList())
    )
    QuestlineTheme {
        UpcomingScreen(UpcomingState(LocalDate(2026, 12, 24), days), {}, MeetingActions(), {})
    }
}
