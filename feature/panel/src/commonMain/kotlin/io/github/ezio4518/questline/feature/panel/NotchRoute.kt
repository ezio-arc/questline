package io.github.ezio4518.questline.feature.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.feature.components.CheerHost
import io.github.ezio4518.questline.feature.prompts.MessageBar
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel

/**
 * [NotchScreen] on real data.
 *
 * @param onEarsChange the closed notch is wider with them, and so is the place that opens it.
 */
@Composable
fun NotchRoute(
    state: PanelState,
    place: NotchPlace,
    todayViewModel: TodayViewModel,
    promptsViewModel: PromptsViewModel,
    onEarsChange: (Boolean) -> Unit,
    onEventOpen: (EventLink) -> Unit,
    modifier: Modifier = Modifier
) {
    val today by todayViewModel.state.collectAsStateWithLifecycle()
    val prompt by promptsViewModel.prompt.collectAsStateWithLifecycle()
    val message by promptsViewModel.message.collectAsStateWithLifecycle()
    val ears = today?.ears()
    val latestOnEarsChange by rememberUpdatedState(onEarsChange)

    LaunchedEffect(state.goal) { state.goal?.let { state.moveTo(it) } }
    LaunchedEffect(ears == null) { latestOnEarsChange(ears != null) }
    CheerHost(promptsViewModel.cheers, modifier) {
        // A menu is a layer of its own and would stay on the screen, so closing starts all anew.
        key(state.isOpen) {
            NotchScreen(
                openness = { state.openness },
                place = place,
                ears = ears,
                today = today,
                prompt = prompt,
                draft = state.draft,
                onAnswer = promptsViewModel::answer,
                onDraftChange = { state.draft = it },
                onAdd = {
                    state.draft = null
                    todayViewModel.add(it)
                },
                onAction = promptsViewModel::act,
                onEventOpen = onEventOpen
            ) {
                MessageBar(message, promptsViewModel::undo, promptsViewModel::forget)
            }
        }
    }
}
