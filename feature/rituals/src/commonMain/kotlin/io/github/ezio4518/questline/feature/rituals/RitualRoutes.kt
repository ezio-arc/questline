package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.WhichOnesSheet
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

/** [LockInScreen] on real data. */
@Composable
fun LockInRoute(
    viewModel: LockInViewModel,
    onAction: (TaskAction) -> Unit,
    onClose: () -> Unit,
    meetingActions: MeetingActions,
    onCalendarFix: (CalendarProblem) -> Unit,
    messageBar: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TimeOnScreen(viewModel::appear, viewModel::disappear)
    state?.let {
        LockInScreen(
            state = it,
            onAction = onAction,
            onAdd = viewModel::add,
            onKeep = viewModel::keep,
            onFinish = {
                viewModel.finish()
                onClose()
            },
            onClose = onClose,
            meetingActions = meetingActions,
            onCalendarFix = onCalendarFix,
            modifier = modifier,
            messageBar = messageBar
        )
    }
}

/** [WrapUpScreen] on real data. */
@Composable
fun WrapUpRoute(
    viewModel: WrapUpViewModel,
    onAction: (TaskAction) -> Unit,
    onClose: () -> Unit,
    messageBar: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TimeOnScreen(viewModel::appear, viewModel::disappear)
    state?.let {
        WrapUpScreen(
            state = it,
            onAction = onAction,
            onFinish = {
                viewModel.finish()
                onClose()
            },
            onClose = onClose,
            modifier = modifier,
            messageBar = messageBar
        )
    }
}

/** [CatchUpScreen] on real data. */
@Composable
fun CatchUpRoute(
    viewModel: CatchUpViewModel,
    onAction: (TaskAction) -> Unit,
    onClose: () -> Unit,
    messageBar: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hasTasks = state?.days?.isNotEmpty() == true
    LaunchedEffect(viewModel, hasTasks) { if (hasTasks) viewModel.shown() }
    state?.let {
        CatchUpScreen(
            state = it,
            onAction = onAction,
            onMoveAll = viewModel::moveAllToToday,
            onVaultAll = { viewModel.sendAllToVault() },
            onClose = onClose,
            modifier = modifier,
            messageBar = messageBar
        )
    }
    val asksWhich by viewModel.asksWhich.collectAsStateWithLifecycle()
    if (asksWhich) {
        WhichOnesSheet(
            action = QuestlineTheme.words.sendAllToVault,
            title = null,
            onChoose = viewModel::sendAllToVault,
            onCancel = viewModel::keepAll
        )
    }
}

@Composable
private fun TimeOnScreen(onAppear: () -> Unit, onDisappear: () -> Unit) {
    val appear by rememberUpdatedState(onAppear)
    val disappear by rememberUpdatedState(onDisappear)
    LifecycleStartEffect(Unit) {
        appear()
        onStopOrDispose { disappear() }
    }
}
