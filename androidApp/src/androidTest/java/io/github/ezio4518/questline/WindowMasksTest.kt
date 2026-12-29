package io.github.ezio4518.questline

import android.view.View
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import curtains.Curtains
import io.github.ezio4518.questline.logging.WindowMasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WindowMasksTest {
    @get:Rule(order = 0)
    val data = SampleTasks()

    @get:Rule(order = 1)
    val app = createAndroidComposeRule<MainActivity>()

    private val masked = mutableSetOf<View>()

    @Test
    fun aSheetIsHiddenAsWellAsTheActivity() {
        app.waitForText("Submit visa form")
        app.runOnUiThread {
            assertTrue(WindowMasks { masked += it }.coverAll(app.activity.window.decorView))
        }

        app.onNodeWithText("Add a quest…").performClick()
        app.waitForText("Add")

        app.runOnUiThread {
            assertTrue(masked.size > 1)
            assertEquals(emptyList<View>(), Curtains.rootViews - masked)
        }
    }
}
