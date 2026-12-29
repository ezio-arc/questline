package io.github.ezio4518.questline.feature.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.feature.onboarding.IntroLogin
import io.github.ezio4518.questline.feature.onboarding.OnboardingRoute
import io.github.ezio4518.questline.feature.settings.AccountState
import io.github.ezio4518.questline.feature.settings.AccountViewModel
import io.github.ezio4518.questline.feature.settings.GoogleLogin
import io.github.ezio4518.questline.feature.settings.text
import org.koin.compose.viewmodel.koinViewModel

/** The pages with the login of the device. It is empty until the account is read. */
@Composable
internal fun IntroRoute(
    account: AccountViewModel,
    google: GoogleLogin,
    onNoticeFix: (NoticeProblem) -> Unit,
    onCalendarConnect: () -> Unit
) {
    val state by account.state.collectAsStateWithLifecycle()
    state?.let {
        OnboardingRoute(
            viewModel = koinViewModel(),
            login = it.toIntroLogin(),
            onSignIn = { account.signIn(google) },
            onNoticeFix = onNoticeFix,
            onCalendarConnect = onCalendarConnect
        )
    }
}

internal fun AccountState.toIntroLogin(): IntroLogin {
    val isSignedIn = backup.user != null
    val hasTasks = backup.syncedAt != null || (backup.problem != null && !backup.isRunning)
    return IntroLogin(
        isSignedIn = isSignedIn,
        isBusy = isBusy,
        isReady = isSignedIn && !isBusy && hasTasks,
        problem = problem?.text()
    )
}
