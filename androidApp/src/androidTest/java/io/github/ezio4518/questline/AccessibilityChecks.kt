package io.github.ezio4518.questline

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.AppSettings
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext

/** Before Android 14, Google's checker doesn't see what Compose draws, and finds nothing. */
internal const val CHECKS_SEE_COMPOSE = 34

/**
 * Google's own checks: contrast, the size of what a finger hits, a name for everything that TalkBack
 * stops at, and no name twice. After this, every tap checks the screen too.
 */
internal fun ComposeTestRule.enableStrictChecks() = enableAccessibilityChecks(
    AccessibilityValidator()
        .setRunChecksFromRootView(true)
        // Without a picture of the screen, the contrast is not checked.
        .setCaptureScreenshots(true)
        .setThrowExceptionFor(AccessibilityCheckResultType.WARNING)
)

/** Questline's own colours, because the ones of the wallpaper are different on every phone. */
internal fun ComposeTestRule.useOwnColours(change: (AppSettings) -> AppSettings = { it }) {
    runBlocking {
        GlobalContext.get().get<SettingsRepository>()
            .update { change(it).copy(wallpaperColors = false) }
    }
    waitForIdle()
}

internal fun ComposeTestRule.checkAccessibility() {
    waitForIdle()
    onRoot().tryPerformAccessibilityChecks()
}
