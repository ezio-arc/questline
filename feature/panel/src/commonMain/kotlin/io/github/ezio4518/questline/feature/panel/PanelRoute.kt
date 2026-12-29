package io.github.ezio4518.questline.feature.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.feature.components.CheerHost
import io.github.ezio4518.questline.feature.components.LinkOpener
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.prompts.MessageBar
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import io.github.ezio4518.questline.feature.today.shownOn

/**
 * [PanelScreen] on real data.
 *
 * @param onAppOpen gets the task to show, or null for the app as it is.
 * @param onLinkOpen gets the address of a link in a title.
 */
@Composable
fun PanelRoute(
    state: PanelState,
    side: PanelSide,
    todayViewModel: TodayViewModel,
    promptsViewModel: PromptsViewModel,
    onAppOpen: (TaskId?) -> Unit,
    onEventOpen: (EventLink) -> Unit,
    onLinkOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val today by todayViewModel.state.collectAsStateWithLifecycle()
    val prompt by promptsViewModel.prompt.collectAsStateWithLifecycle()
    val message by promptsViewModel.message.collectAsStateWithLifecycle()
    val area = state.areas.shownOn(today)

    LaunchedEffect(state.goal) {
        val wasIn = state.isIn
        state.goal?.let { state.moveTo(it) }
        val comesIn = state.isIn && !wasIn
        val isEmpty = todayViewModel.state.value?.isEmpty == true
        if (comesIn && isEmpty && state.draft == null) state.draft = state.newDraft()
    }
    LinkOpener(onLinkOpen) {
        CheerHost(promptsViewModel.cheers, modifier) {
            PanelScreen(
                openness = { state.openness },
                side = side,
                today = today,
                area = area,
                prompt = prompt,
                draft = state.draft,
                takesKeyboard = state.isIn,
                visit = state.visits,
                onAreaChoose = { state.areas.area = it },
                onAnswer = promptsViewModel::answer,
                onDraftChange = { state.draft = it },
                onDraftLeave = { state.leaveForm(state::close) },
                onAdd = { state.add(it, todayViewModel) },
                onAction = {
                    if (it is TaskAction.Open) onAppOpen(it.id) else promptsViewModel.act(it)
                },
                onAppOpen = { onAppOpen(null) },
                onEventOpen = onEventOpen,
                onSwipe = state::follow,
                onSwipeBack = state::stay,
                onClose = state::close
            ) {
                MessageBar(
                    message = message,
                    onUndo = promptsViewModel::undo,
                    onTimeUp = promptsViewModel::forget,
                    isCovered = prompt != null
                )
            }
        }
    }
}
