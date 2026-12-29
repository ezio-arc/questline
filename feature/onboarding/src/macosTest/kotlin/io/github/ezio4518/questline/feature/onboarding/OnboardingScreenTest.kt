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
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class OnboardingScreenTest {
    private var step by mutableStateOf(IntroStep.WELCOME)
    private var login by mutableStateOf(IntroLogin(isSignedIn = true))

    private fun ComposeUiTest.show() = setContent {
        QuestlineTheme {
            OnboardingScreen(
                state = OnboardingState(step, IntroStep.ON_PHONE, AppSettings()),
                login = login,
                actions = OnboardingActions()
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
