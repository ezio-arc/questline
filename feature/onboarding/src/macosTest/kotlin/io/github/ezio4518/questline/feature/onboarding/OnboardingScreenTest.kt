package io.github.ezio4518.questline.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnboardingScreenTest {
    private var step by mutableStateOf(IntroStep.WELCOME)
    private var login by mutableStateOf(IntroLogin(isSignedIn = true))

    private var settings by mutableStateOf(AppSettings())

    private fun ComposeUiTest.show(steps: List<IntroStep> = IntroStep.ON_PHONE) = setContent {
        QuestlineTheme {
            OnboardingScreen(
                state = OnboardingState(step, steps, settings),
                login = login,
                actions = OnboardingActions(onChange = { change -> settings = change(settings) })
            )
        }
    }

    @Test
    fun theWayOnWaitsForTheTasksOfTheAccount() = runComposeUiTest {
        show()
        onNodeWithText("Next").assertIsNotEnabled()

        login = login.copy(isReady = true)
        onNodeWithText("Next").assertIsEnabled()
    }

    @Test
    fun aScreenReaderHearsWhichPageIsNew() = runComposeUiTest {
        step = IntroStep.TIERS
        show()
        val title = "What matters, on top"
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title)).assertExists()
    }

    @Test
    fun sharingIsOffUntilTheUserTurnsItOnOnAPhone() = sharingIsAsked(IntroStep.ON_PHONE)

    @Test
    fun sharingIsOffUntilTheUserTurnsItOnOnAMac() = sharingIsAsked(IntroStep.ON_MAC)

    private fun sharingIsAsked(steps: List<IntroStep>) = runComposeUiTest {
        step = IntroStep.PHONE
        show(steps)
        val row = onNodeWithText(GenZWords.settings.shareUsage).performScrollTo()
        row.assertIsOff()

        row.performClick()
        row.assertIsOn()
        assertTrue(settings.shareUsage)
    }

    @Test
    fun aKeyboardGoesPastThePicture() = runComposeUiTest {
        step = IntroStep.TIERS
        show()
        val stops = List(6) {
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            onNode(isFocused(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }
        val buttons = listOf(
            onNodeWithContentDescription(GenZWords.back),
            onNodeWithText("Skip"),
            onNodeWithText("Next")
        )
        assertEquals(
            buttons.map { it.fetchSemanticsNode().boundsInRoot }.toSet(),
            stops.toSet()
        )
    }
}
