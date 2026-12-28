package io.github.ezio4518.questline.mac

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import platform.AppKit.NSHapticFeedbackManager
import platform.AppKit.NSHapticFeedbackPatternAlignment
import platform.AppKit.NSHapticFeedbackPatternLevelChange
import platform.AppKit.NSHapticFeedbackPerformanceTimeNow

/**
 * The ticks of a drag, on a trackpad that can give them. The other kinds stay silent, because they
 * come with a click, and the trackpad ticks for that by itself.
 */
internal object TrackpadTicks : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val pattern = when (hapticFeedbackType) {
            HapticFeedbackType.SegmentFrequentTick -> NSHapticFeedbackPatternAlignment
            HapticFeedbackType.SegmentTick -> NSHapticFeedbackPatternLevelChange
            else -> return
        }
        NSHapticFeedbackManager.defaultPerformer
            .performFeedbackPattern(pattern, NSHapticFeedbackPerformanceTimeNow)
    }
}
