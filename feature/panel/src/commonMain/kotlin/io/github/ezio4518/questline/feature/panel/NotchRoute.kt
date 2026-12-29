package io.github.ezio4518.questline.feature.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.feature.components.LinkOpener
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.prompts.MessageBar
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import io.github.ezio4518.questline.feature.today.shownOn

/**
 * [NotchScreen] on real data.
 *
 * @param showsDay whether anything may be beside the closed notch.
 * @param onAppOpen gets the task to show, or null for the app as it is.
 * @param onClose the user is done with the panel.
 * @param onBusyChange something typed or asked came or went, which [NotchIntent] has to know.
 * @param onLinkOpen gets the address of a link in a title.
 * @param onEarsChange the closed notch is wider with them, and so is the place that opens it.
 */
@Composable
fun NotchRoute(
    state: PanelState,
    place: NotchPlace,
    todayViewModel: TodayViewModel,
    promptsViewModel: PromptsViewModel,
    showsDay: Boolean,
    onAppOpen: (TaskId?) -> Unit,
    onEarsChange: (Boolean) -> Unit,
    onBusyChange: () -> Unit,
    onClose: () -> Unit,
    onEventOpen: (EventLink) -> Unit,
    onLinkOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val today by todayViewModel.state.collectAsStateWithLifecycle()
    val prompt by promptsViewModel.prompt.collectAsStateWithLifecycle()
    val message by promptsViewModel.message.collectAsStateWithLifecycle()
    val area = state.areas.shownOn(today)
    val ears = today?.takeIf { showsDay }?.ears()
    val latestOnEarsChange by rememberUpdatedState(onEarsChange)
    val latestOnBusyChange by rememberUpdatedState(onBusyChange)

    LaunchedEffect(state.goal) { state.goal?.let { state.moveTo(it) } }
    LaunchedEffect(ears == null) { latestOnEarsChange(ears != null) }
    LaunchedEffect(prompt == null, state.draft?.isBlank != false) { latestOnBusyChange() }
    LinkOpener(onLinkOpen) {
        key(state.visits) {
            NotchScreen(
                openness = { state.openness },
                place = place,
                ears = ears,
                today = today,
                area = area,
                prompt = prompt,
                draft = state.draft,
                isOpen = state.isOpen,
                cheers = promptsViewModel.cheers,
                cursor = state.cursor,
                onAreaChoose = { state.areas.area = it },
                onAnswer = promptsViewModel::answer,
                onDraftChange = { state.draft = it },
                onDraftLeave = { state.leaveForm(onClose) },
                onAdd = { state.add(it, todayViewModel) },
                onAction = {
                    if (it is TaskAction.Open) onAppOpen(it.id) else promptsViewModel.act(it)
                },
                onAppOpen = { onAppOpen(null) },
                onEventOpen = onEventOpen,
                modifier = modifier
            ) {
                MessageBar(
                    message = message,
                    onUndo = promptsViewModel::undo,
                    onTimeUp = promptsViewModel::forget,
                    sideSpace = 0.dp,
                    isCovered = prompt != null
                )
            }
        }
    }
}
