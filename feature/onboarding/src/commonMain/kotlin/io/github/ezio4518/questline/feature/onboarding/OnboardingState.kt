package io.github.ezio4518.questline.feature.onboarding

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.NoticeHealth
import io.github.ezio4518.questline.core.model.PanelHealth

/**
 * @property steps the pages for this user. Who has tasks already needs no first one.
 * @property hasNotch whether a display with a notch is connected to this Mac.
 * @property notSaved the last button did nothing, for example because the storage is full.
 */
@Immutable
data class OnboardingState(
    val step: IntroStep,
    val steps: List<IntroStep>,
    val settings: AppSettings,
    val panel: PanelHealth = PanelHealth(),
    val notices: NoticeHealth = NoticeHealth(),
    val notSaved: Boolean = false,
    val hasNotch: Boolean = false
) {
    val isFirst: Boolean get() = step == steps.first()

    val isLast: Boolean get() = step == steps.last()

    /** The user came from Settings, and Back on the first page leads there again. */
    val isReading: Boolean get() = settings.intro == Intro.OPEN_AGAIN

    val canGoBack: Boolean get() = !isFirst || isReading

    /** The edge panel and its helpers are only there on a phone. */
    val isPhone: Boolean get() = IntroStep.PANEL in steps

    val hasPanel: Boolean get() = settings.panel.isOn && panel.isAllowed
}

/** Shows a part of the app in small, and can be skipped together with the others. */
internal val IntroStep.isTour: Boolean
    get() = when (this) {
        IntroStep.TIERS, IntroStep.PANEL, IntroStep.NOTCH, IntroStep.PUSHES -> true
        IntroStep.WELCOME, IntroStep.RHYTHM, IntroStep.PHONE, IntroStep.FIRST_TASK -> false
    }

/**
 * The login as the first page sees it.
 *
 * @property isReady signed in, and the tasks of the account are here or can't be had now.
 * @property problem why the last try did nothing.
 */
@Immutable
data class IntroLogin(
    val isSignedIn: Boolean = false,
    val isBusy: Boolean = false,
    val isReady: Boolean = false,
    val problem: String? = null
)
