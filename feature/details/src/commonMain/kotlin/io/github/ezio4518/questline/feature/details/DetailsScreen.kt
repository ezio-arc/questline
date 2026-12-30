package io.github.ezio4518.questline.feature.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.words.DetailsTexts
import io.github.ezio4518.questline.core.words.minutesText
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.core.words.textOn
import io.github.ezio4518.questline.core.words.textSeenFrom
import io.github.ezio4518.questline.feature.components.Place
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskBadges
import io.github.ezio4518.questline.feature.components.TaskMenu
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.ValueRow
import io.github.ezio4518.questline.feature.components.hasLinks
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.withLinks
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Between the edge of a [TextButton] and its text. */
private val TEXT_BUTTON_PADDING =
    ButtonDefaults.TextButtonContentPadding.calculateStartPadding(LayoutDirection.Ltr)

/** All of one task. A done task only shows, until it is taken back. */
@Composable
fun DetailsScreen(
    state: DetailsState.Shown,
    onAction: (TaskAction) -> Unit,
    onEdit: (onSaved: () -> Unit, change: (TaskDetails) -> TaskDetails) -> Unit,
    steps: StepActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    var editing by rememberSaveable { mutableStateOf<Field?>(null) }
    val task = state.task
    Scaffold(
        modifier = modifier,
        topBar = { TopBar(task, onAction, onBack) },
        snackbarHost = messageBar
    ) { insets ->
        Column(
            modifier = Modifier
                .padding(insets)
                .consumeWindowInsets(insets)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl)
        ) {
            Title(task, onClick = { editing = Field.TITLE })
            Fields(state, onAction, onOpen = { editing = it })
            Notes(state.details.notes, !task.isDone, onClick = { editing = Field.NOTES })
            if (state.steps.isNotEmpty() || !task.isDone) {
                Checklist(state.steps, !task.isDone, steps)
            }
            if (state.pushes.isNotEmpty()) PushHistory(state.pushes, state.today)
            Buttons(task, onAction, Modifier.align(Alignment.End))
        }
    }
    editing?.takeIf { !task.isDone }?.let { field ->
        FieldDialog(
            field = field,
            details = state.details,
            today = state.today,
            onEdit = { change -> onEdit({ editing = null }, change) },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun TopBar(task: TaskRowState, onAction: (TaskAction) -> Unit, onBack: () -> Unit) {
    val words = QuestlineTheme.words
    val insets = ScaffoldDefaults.contentWindowInsets
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
    Row(
        modifier = Modifier.windowInsetsPadding(insets).padding(horizontal = Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(QuestlineIcons.Back, words.back) }
        Spacer(Modifier.weight(1f))
        TaskMenu(task, onAction, description = words.more)
    }
}

@Composable
private fun Title(task: TaskRowState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val words = QuestlineTheme.words
    // A task has no tier in the Vault. It starts in Side Quest when it leaves.
    val isInVault = task.place == Place.VAULT
    val isMain = task.tier == Tier.MAIN && !isInVault
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = if (isInVault) words.vault else words.tier(task.tier),
            color = if (isMain) colors.primary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.clickable(!task.isDone, role = Role.Button, onClick = onClick),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = withLinks(task.title),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium
            )
            if (!task.isDone) {
                Icon(QuestlineIcons.Edit, contentDescription = null, tint = colors.primary)
            }
        }
        if (!task.isDone && hasLinks(task.title)) {
            TextButton(onClick, Modifier.offset(x = -TEXT_BUTTON_PADDING)) {
                Text(DetailsTexts.EDIT_TITLE)
            }
        }
        TaskBadges(task)
    }
}

@Composable
private fun Fields(
    state: DetailsState.Shown,
    onAction: (TaskAction) -> Unit,
    onOpen: (Field) -> Unit
) {
    val words = QuestlineTheme.words
    val details = state.details
    val canEdit = !state.task.isDone
    // Without a day a reminder never rings and a repeat never comes.
    val waitsForDay = canEdit && state.plannedDate == null

    @Composable
    fun FieldRow(field: Field, title: String, value: String?, needsDay: Boolean = false) {
        val isOff = needsDay && waitsForDay
        ValueRow(
            title = title,
            value = value ?: DetailsTexts.NONE,
            onClick = { onOpen(field) },
            detail = DetailsTexts.NEEDS_DAY.takeIf { isOff },
            enabled = canEdit && !isOff
        )
    }

    RowGroup(DetailsTexts.DETAILS) {
        ValueRow(
            title = DetailsTexts.PLANNED,
            value = state.plannedDate?.textSeenFrom(state.today) ?: words.vault,
            onClick = { onAction(TaskAction.PickDate(state.task.id)) },
            enabled = canEdit
        )
        FieldRow(Field.DUE, DetailsTexts.DUE_DATE, details.dueDate?.textSeenFrom(state.today))
        FieldRow(
            Field.REMINDER,
            DetailsTexts.REMINDER,
            details.reminderTime?.textOn(state.plannedDay, QuestlineTheme.clock),
            needsDay = true
        )
        FieldRow(Field.ESTIMATE, DetailsTexts.ESTIMATE, details.estimateMin?.let(::minutesText))
        FieldRow(Field.REPEAT, DetailsTexts.REPEAT, details.repeatRule?.text(), needsDay = true)
        FieldRow(Field.AREA, DetailsTexts.AREA, details.area?.text)
    }
}

@Composable
private fun Notes(notes: String?, canEdit: Boolean, onClick: () -> Unit) {
    if (notes == null && !canEdit) return
    RowGroup(DetailsTexts.NOTES) {
        Text(
            text = notes?.let { withLinks(it) } ?: AnnotatedString(DetailsTexts.ADD_NOTES),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(canEdit, role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(Spacing.l),
            color = with(MaterialTheme.colorScheme) {
                if (notes == null) onSurfaceVariant else onSurface
            },
            style = MaterialTheme.typography.bodyLarge
        )
        if (canEdit && notes != null && hasLinks(notes)) {
            TextButton(onClick, Modifier.padding(horizontal = Spacing.xs)) {
                Text(DetailsTexts.EDIT_NOTES)
            }
        }
    }
}

@Composable
private fun PushHistory(pushes: List<PushEvent>, today: LocalDate) {
    RowGroup(DetailsTexts.PUSH_HISTORY) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)
        ) {
            for (push in pushes) {
                Text(push.text(today), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** What the user does most often to a task in this place. The menu has the rest. */
@Composable
private fun Buttons(
    task: TaskRowState,
    onAction: (TaskAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val words = QuestlineTheme.words
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        when (task.place) {
            Place.TODAY ->
                FilledTonalButton({ onAction(TaskAction.Push(task.id)) }) { Text(words.push) }

            Place.UPCOMING, Place.VAULT ->
                FilledTonalButton({ onAction(TaskAction.PlanToday(task.id)) }) {
                    Text(words.doItToday)
                }

            Place.DONE -> Unit
        }
        Button({ onAction(TaskAction.ChangeDone(task.id, !task.isDone)) }) {
            Text(if (task.isDone) words.notDone else words.done)
        }
    }
}

@Preview
@Composable
private fun DetailsPreview() {
    val today = LocalDate(2026, 12, 24)
    QuestlineTheme {
        DetailsScreen(
            state = DetailsState.Shown(
                day = AppDay(today, startsAt = LocalTime(4, 0)),
                task = TaskRowState(TaskId("a"), "Submit visa form", Tier.MAIN, overdue = true),
                details = TaskDetails("Submit visa form", notes = "The photo is in the folder"),
                plannedDate = today
            ),
            onAction = {},
            onEdit = { _, _ -> },
            steps = StepActions({ _, _ -> }, { _, _ -> }, {}),
            onBack = {}
        )
    }
}
