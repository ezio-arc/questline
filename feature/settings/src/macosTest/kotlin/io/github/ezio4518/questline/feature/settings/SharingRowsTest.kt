package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SharingRowsTest {
    private val texts = GenZWords.settings
    private var settings by mutableStateOf(AppSettings())

    private fun ComposeUiTest.show(recordsScreens: Boolean) = setContent {
        QuestlineTheme {
            SettingsScreen(
                state = SettingsState(
                    settings,
                    AboutApp(
                        version = "1.0",
                        hasWallpaperColors = false,
                        handleCanHide = false,
                        alarmsNeedPermission = false,
                        recordsScreens = recordsScreens
                    )
                ),
                onChange = { change -> settings = change(settings) },
                panelActions = PanelActions(),
                onNoticesOpen = {},
                onAlarmsOpen = {},
                onCalendarConnect = {},
                onCalendarFix = {}
            )
        }
    }

    private fun ComposeUiTest.row(title: String) = onNodeWithText(title).performScrollTo()

    @Test
    fun recordingsHaveTheirOwnSwitchThatWaitsForTheOneAbove() = runComposeUiTest {
        show(recordsScreens = true)
        row(texts.shareUsage).assertIsOff()
        row(texts.recordScreens).assertIsOff().assertIsNotEnabled()

        row(texts.shareUsage).performClick()
        row(texts.recordScreens).assertIsOff().assertIsEnabled().performClick()
        row(texts.recordScreens).assertIsOn()
        assertTrue(settings.mayRecord)

        row(texts.shareUsage).performClick()
        row(texts.recordScreens).assertIsOff().assertIsNotEnabled()
        assertFalse(settings.mayRecord)
    }

    @Test
    fun aDeviceWithoutRecordingsHasNoSwitchForThem() = runComposeUiTest {
        show(recordsScreens = false)
        row(texts.shareUsage).assertExists()
        onNodeWithText(texts.recordScreens).assertDoesNotExist()
    }
}
