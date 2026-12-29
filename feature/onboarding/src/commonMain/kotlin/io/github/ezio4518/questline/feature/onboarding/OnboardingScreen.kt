package io.github.ezio4518.questline.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.words.AccountTexts
import io.github.ezio4518.questline.core.words.onboarding
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/** Too low for a field between the top, the buttons and a keyboard. */
private val LOW = 480.dp

@Composable
fun OnboardingScreen(
    state: OnboardingState,
    login: IntroLogin,
    actions: OnboardingActions,
    modifier: Modifier = Modifier
) {
    val words = QuestlineTheme.words
    var firstTask by rememberSaveable { mutableStateOf("") }
    val isLow = LocalWindowInfo.current.containerDpSize.height < LOW
    val wayOn = @Composable { modifier: Modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.notSaved) Notice(words.notSaved, QuestlineIcons.Warning)
            Dots(state)
            WayOn(state, login, firstTask, actions)
        }
    }
    Scaffold(
        modifier = modifier.imePadding(),
        topBar = { TopRow(state, actions) },
        bottomBar = {
            val inset = Modifier.windowInsetsPadding(insets(WindowInsetsSides.Bottom))
            if (isLow && state.step == IntroStep.FIRST_TASK) {
                Spacer(inset)
            } else {
                wayOn(inset.padding(horizontal = Spacing.xl, vertical = Spacing.m))
            }
        }
    ) { insets ->
        AnimatedContent(
            targetState = state.step,
            modifier = Modifier.padding(insets).consumeWindowInsets(insets).fillMaxSize()
        ) { step ->
            Column(
                modifier = Modifier
                    .semantics { paneTitle = words.onboarding.title(step, state.hasNotch) }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.xl, vertical = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl)
            ) {
                Page(step, state, login, firstTask, { firstTask = it }, actions)
                if (isLow && step == IntroStep.FIRST_TASK) wayOn(Modifier)
            }
        }
    }
}

@Composable
private fun TopRow(state: OnboardingState, actions: OnboardingActions) = Row(
    modifier = Modifier
        .windowInsetsPadding(insets(WindowInsetsSides.Top))
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .padding(horizontal = Spacing.s),
    verticalAlignment = Alignment.CenterVertically
) {
    if (state.canGoBack) {
        IconButton(onClick = actions.onBack) {
            Icon(QuestlineIcons.Back, QuestlineTheme.words.back)
        }
    }
    Spacer(Modifier.weight(1f))
    if (state.step.isTour) {
        TextButton(onClick = actions.onPicturesSkip) { Text(QuestlineTheme.words.onboarding.skip) }
    }
}

/** How far the user is. */
@Composable
private fun Dots(state: OnboardingState) {
    val colors = MaterialTheme.colorScheme
    val progress = QuestlineTheme.words.onboarding
        .progress(state.steps.indexOf(state.step) + 1, state.steps.size)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = progress },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s)
    ) {
        for (step in state.steps) {
            val color = if (step == state.step) colors.primary else colors.surfaceContainerHighest
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
    }
}

@Composable
private fun WayOn(
    state: OnboardingState,
    login: IntroLogin,
    firstTask: String,
    actions: OnboardingActions
) {
    val words = QuestlineTheme.words
    val texts = remember(words) { words.onboarding }
    val onNext = { actions.onNext(true) }
    val onSkip = { actions.onNext(false) }
    when {
        state.step == IntroStep.WELCOME && !login.isSignedIn -> {
            MainButton(
                text = if (login.isBusy) AccountTexts.SIGNING_IN else AccountTexts.SIGN_IN,
                onClick = actions.onSignIn,
                enabled = !login.isBusy
            )
            OtherButton(texts.withoutAccount, onSkip)
        }

        state.step == IntroStep.FIRST_TASK -> {
            MainButton(texts.start, { actions.onFinish(firstTask) }, firstTask.isFirstTask)
            OtherButton(texts.skip, onSkip)
        }

        else -> MainButton(
            text = if (state.isLast) texts.start else texts.next,
            onClick = onNext,
            // Where it leads depends on whether the account has tasks.
            enabled = state.step != IntroStep.WELCOME || login.isReady
        )
    }
}

internal val String.isFirstTask: Boolean
    get() = isNotBlank() && trim().length <= Task.MAX_TITLE_LENGTH

@Composable
private fun MainButton(text: String, onClick: () -> Unit, enabled: Boolean = true) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled) { Text(text) }

@Composable
private fun OtherButton(text: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(text) }

@Composable
private fun insets(side: WindowInsetsSides) =
    ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + side)

@Preview
@Composable
private fun OnboardingPreview() {
    QuestlineTheme {
        OnboardingScreen(
            state = OnboardingState(IntroStep.TIERS, IntroStep.ON_PHONE, AppSettings()),
            login = IntroLogin(),
            actions = OnboardingActions()
        )
    }
}
