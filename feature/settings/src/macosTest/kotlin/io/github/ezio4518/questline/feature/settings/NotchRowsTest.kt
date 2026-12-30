package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.words.MacTexts
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class NotchRowsTest {
    private val withoutNotch = SettingsState(
        settings = AppSettings(),
        about = AboutApp(
            version = "1.0",
            hasWallpaperColors = false,
            handleCanHide = false,
            alarmsNeedPermission = false,
            recordsScreens = false
        )
    )
    private var state by mutableStateOf(withoutNotch)

    @Test
    fun theSwitchesOfTheNotchAreOnlyThereTogetherWithIt() = runComposeUiTest {
        setContent {
            QuestlineTheme {
                NotchRows(state, onChange = {}, onStartAtLoginChange = {})
            }
        }
        onNodeWithText(MacTexts.settings(hasNotch = false)).assertExists()
        onNodeWithText(MacTexts.SHOWS_DAY).assertDoesNotExist()
        onNodeWithText(MacTexts.IN_FULL_SCREEN).assertDoesNotExist()
        onNodeWithText(MacTexts.AT_LOGIN).assertExists()

        state = withoutNotch.copy(hasNotch = true)
        waitForIdle()
        onNodeWithText(MacTexts.settings(hasNotch = true)).assertExists()
        onNodeWithText(MacTexts.SHOWS_DAY).assertExists()
        onNodeWithText(MacTexts.IN_FULL_SCREEN).assertExists()
        onNodeWithText(MacTexts.AT_LOGIN).assertExists()
    }
}
