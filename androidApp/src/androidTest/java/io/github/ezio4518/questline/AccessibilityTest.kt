package io.github.ezio4518.questline

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.filters.SdkSuppress
import io.github.ezio4518.questline.core.model.ThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The pages of the first start have theirs in [IntroFlowTest]. */
@SdkSuppress(minSdkVersion = CHECKS_SEE_COMPOSE)
class AccessibilityTest {
    @get:Rule(order = 0)
    val data = SampleTasks()

    @get:Rule(order = 1)
    val app = createAndroidComposeRule<MainActivity>()

    @Before
    fun start() {
        app.waitForText("Submit visa form")
        data.changeTo("Order protein") { copy(plannedDate = null) }
        app.enableStrictChecks()
    }

    private fun open(tab: String) = app.onNode(hasText(tab) and hasClickAction()).performClick()

    private fun checkAllTabs() {
        app.checkAccessibility()
        open("Upcoming")
        app.waitForText("The next 7 days and later. Hold a task and drag it to another day.")
        app.checkAccessibility()
        open("The Vault")
        app.waitForText("Order protein")
        app.checkAccessibility()
        open("Settings")
        app.waitForText("Behaviour")
        app.checkAccessibility()
        for (row in listOf("Push escalation", "Theme", "Export everything")) {
            app.onNodeWithText(row).performScrollTo()
            app.checkAccessibility()
        }
    }

    private fun use(theme: ThemeMode) = app.useOwnColours { it.copy(theme = theme) }

    @Test
    fun theTabsInTheDark() {
        use(ThemeMode.DARK)
        checkAllTabs()
    }

    @Test
    fun theTabsInTheLight() {
        use(ThemeMode.LIGHT)
        checkAllTabs()
    }

    @Test
    fun theDetailsOfATask() {
        use(ThemeMode.DARK)
        app.onNodeWithText("Submit visa form").performClick()
        app.waitForText("Notes")
        app.checkAccessibility()
    }
}
