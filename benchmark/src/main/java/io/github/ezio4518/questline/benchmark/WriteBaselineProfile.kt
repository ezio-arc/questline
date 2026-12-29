package io.github.ezio4518.questline.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import org.junit.Rule
import org.junit.Test

/** Lists the code of the start and of the panel, so that Android compiles it at the installation. */
class WriteBaselineProfile {
    @get:Rule
    val rule = BaselineProfileRule()

    /** Only this one says what stands together in the first file of the app, so it does nothing else. */
    @Test
    fun writeStart() {
        MacrobenchmarkScope(APP, launchWithClearTask = true).startOnToday()
        rule.collect(packageName = APP, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()
            waitForToday()
        }
    }

    @Test
    fun writePanel() = rule.collect(packageName = APP) {
        turnPanelOn()
        pullPanelOut()
        closePanel()
    }
}
