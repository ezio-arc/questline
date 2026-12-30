package io.github.ezio4518.questline.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test

private const val STARTS = 15

/**
 * From the tap on the icon, with the app not in memory. `timeToFullDisplayMs` ends when the tasks are
 * there. The first frame has none yet.
 */
class StartSpeedTest {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startWithTheProfile() = start(CompilationMode.Partial())

    @Test
    fun startWithoutTheProfile() = start(CompilationMode.None())

    private fun start(compilation: CompilationMode) = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = StartupMode.COLD,
        iterations = STARTS,
        setupBlock = {
            startOnToday()
            pressHome()
        }
    ) {
        startActivityAndWait()
        waitForToday()
    }
}
