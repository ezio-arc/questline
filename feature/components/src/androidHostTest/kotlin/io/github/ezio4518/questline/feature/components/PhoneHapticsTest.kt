package io.github.ezio4518.questline.feature.components

import android.os.VibrationEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhoneHapticsTest {
    @Test
    fun aPassedTaskIsLighterThanANewTier() {
        assertEquals(
            VibrationEffect.EFFECT_TICK,
            effectFor(HapticFeedbackType.SegmentFrequentTick)
        )
        assertEquals(VibrationEffect.EFFECT_CLICK, effectFor(HapticFeedbackType.SegmentTick))
    }

    @Test
    fun aDoneTaskAndASwipeAreFeltToo() {
        assertEquals(VibrationEffect.EFFECT_CLICK, effectFor(HapticFeedbackType.Confirm))
        assertEquals(
            VibrationEffect.EFFECT_TICK,
            effectFor(HapticFeedbackType.GestureThresholdActivate)
        )
    }

    @Test
    fun theLiftStaysWithTheSystem() {
        assertNull(effectFor(HapticFeedbackType.LongPress))
    }
}
