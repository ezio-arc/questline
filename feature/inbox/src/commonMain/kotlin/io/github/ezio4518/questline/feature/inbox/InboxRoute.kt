package io.github.ezio4518.questline.feature.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.words.InboxTexts

/** The address comes from another service, and Android can start more than a browser with one. */
private const val SAFE = "https://"

/**
 * [InboxScreen] on real data. It is empty for the moment of the first read.
 *
 * @param onDismiss says that the item is gone, and can take that back.
 */
@Composable
fun InboxRoute(
    viewModel: InboxViewModel,
    onLinkOpen: (String) -> Unit,
    onSettingsOpen: () -> Unit,
    onDismiss: (text: String, undo: () -> Unit) -> Unit,
    messageBar: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val inbox by viewModel.state.collectAsStateWithLifecycle()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val actions = remember(viewModel, onLinkOpen, onSettingsOpen) {
        InboxActions(
            onToday = { viewModel.planToday(it.id) },
            onVault = { viewModel.keepInVault(it.id) },
            onDismiss = {
                viewModel.dismiss(it.id)
                currentOnDismiss(InboxTexts.dismissed(it.key)) { viewModel.restore(it.id) }
            },
            onLinkOpen = { if (it.startsWith(SAFE)) onLinkOpen(it) },
            onSettingsOpen = onSettingsOpen
        )
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    inbox?.let { InboxScreen(it, actions, modifier, messageBar) }
}
