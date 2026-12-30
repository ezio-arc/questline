package io.github.ezio4518.questline.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.ezio4518.questline.core.model.NoticeProblem

/** [OnboardingScreen] on the stored settings. It is empty for the moment of the first read. */
@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
    login: IntroLogin,
    onSignIn: () -> Unit,
    onNoticeFix: (NoticeProblem) -> Unit,
    onCalendarConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, login) { viewModel.loginIs(login) }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state?.canGoBack == true,
        onBackCompleted = viewModel::back
    )
    val actions = remember(viewModel, onSignIn, onNoticeFix, onCalendarConnect) {
        OnboardingActions(
            onSignIn = {
                viewModel.askedToSignIn()
                onSignIn()
            },
            onNext = viewModel::next,
            onBack = viewModel::back,
            onPicturesSkip = viewModel::skipPictures,
            onFinish = viewModel::finish,
            onChange = viewModel::change,
            onPanelAsk = viewModel::turnPanelOn,
            onBatteryOpen = viewModel::openBatterySettings,
            onNoticeFix = onNoticeFix,
            onCalendarConnect = onCalendarConnect
        )
    }
    state?.let { OnboardingScreen(it, login, actions, modifier) }
}
