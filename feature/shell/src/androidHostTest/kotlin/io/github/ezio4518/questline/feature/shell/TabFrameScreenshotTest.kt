package io.github.ezio4518.questline.feature.shell

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.ScreenOrientation
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import org.junit.Rule
import org.junit.Test

class TabFrameScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = PHONE)

    private fun shoot(showsTabs: Boolean = true, bars: Insets = Insets.NONE, dark: Boolean = true) =
        paparazzi.snapshot {
            SystemBars(bars)
            QuestlineTheme(dark = dark) {
                Box(Modifier.background(UNPAINTED)) {
                    TabFrame(Tab.UPCOMING, onTabChange = {}, showsTabs = showsTabs) { FakeScreen() }
                }
            }
        }

    @Test
    fun upright() = shoot()

    @Test
    fun sideways() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(orientation = ScreenOrientation.LANDSCAPE))
        shoot()
    }

    @Test
    fun largeWindow() {
        paparazzi.unsafeUpdateConfig(TABLET)
        shoot()
    }

    @Test
    fun largeWindowInTheLightTheme() {
        paparazzi.unsafeUpdateConfig(TABLET)
        shoot(dark = false)
    }

    @Test
    fun theNamesStayWholeWithTheLargestFont() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(fontScale = 2f))
        shoot()
    }

    @Test
    fun theNamesStayWholeOnTheNarrowestScreen() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(screenWidth = 840, fontScale = 2f))
        shoot()
    }

    @Test
    fun aRailGrowsWithTheLargestFont() {
        paparazzi.unsafeUpdateConfig(
            PHONE.copy(orientation = ScreenOrientation.LANDSCAPE, fontScale = 2f)
        )
        shoot()
    }

    @Test
    fun aScreenWithoutTabs() = shoot(showsTabs = false)

    @Test
    fun theScreenKeepsClearOfABarOnlyOnce() = shoot(bars = Insets.of(0, 100, 0, 200))

    @Test
    fun theScreenKeepsClearOfABarOnlyOnceBesideTheRail() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(orientation = ScreenOrientation.LANDSCAPE))
        shoot(bars = Insets.of(200, 100, 200, 0))
    }

    private companion object {
        val UNPAINTED = Color.Magenta
        val PHONE = DeviceConfig.PIXEL_6A
        val TABLET = PHONE.copy(
            orientation = ScreenOrientation.LANDSCAPE,
            screenWidth = 1890,
            screenHeight = 2900
        )
    }
}

/** Its corners show how much room the frame leaves it. */
@Composable
private fun FakeScreen() = Scaffold { insets ->
    Box(Modifier.fillMaxSize().padding(insets)) {
        Text("Top", Modifier.align(Alignment.TopStart))
        Text("Bottom", Modifier.align(Alignment.BottomEnd))
    }
}

/** The view above Compose answers, because the window tells it again that there are no bars. */
@Composable
private fun SystemBars(bars: Insets) {
    val parent = LocalView.current.parent as View
    DisposableEffect(parent, bars) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), bars)
            .build()
        ViewCompat.setOnApplyWindowInsetsListener(parent) { _, _ -> insets }
        parent.requestApplyInsets()
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(parent, null) }
    }
}
