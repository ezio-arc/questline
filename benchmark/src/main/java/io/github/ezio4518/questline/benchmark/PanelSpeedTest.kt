package io.github.ezio4518.questline.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test

private const val TIMES = 15

/**
 * The target is 120 ms for a usual opening and 200 ms for the slowest tenth, on a middle-class phone.
 * Nothing here checks it, and an emulator couldn't. The printed line has only the median and the
 * slowest one. The file `*-benchmarkData.json` has every opening, in `runs`.
 */
@OptIn(ExperimentalMetricApi::class)
class PanelSpeedTest {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun openWithTheProfile() = open(CompilationMode.Partial())

    @Test
    fun openWithoutTheProfile() = open(CompilationMode.None())

    private fun open(compilation: CompilationMode) = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(TraceSectionMetric("panel_first_frame"), FrameTimingMetric()),
        compilationMode = compilation,
        iterations = TIMES,
        setupBlock = {
            killProcess()
            turnPanelOn()
        }
    ) {
        pullPanelOut()
        closePanel()
    }
}
