package io.github.ezio4518.questline.feature.components

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/** What the user feels. Before Android 13, an app can't mark a vibration as one for a touch. */
@Composable
internal fun phoneHaptics(): HapticFeedback {
    val context = LocalContext.current
    val system = LocalHapticFeedback.current
    return remember(context, system) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            system
        } else {
            PhoneHaptics(context, system)
        }
    }
}

/**
 * Plays the newer kinds itself, because Samsung's phones stay silent when the system is asked for
 * them. The user's setting for vibrations on touch counts here too.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class PhoneHaptics(context: Context, private val system: HapticFeedback) : HapticFeedback {
    private val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    private val onTouch = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val effect = effectFor(hapticFeedbackType)
        if (vibrator == null || effect == null) {
            system.performHapticFeedback(hapticFeedbackType)
        } else {
            vibrator.vibrate(VibrationEffect.createPredefined(effect), onTouch)
        }
    }
}

/** Null for the kinds that every phone knows. */
internal fun effectFor(kind: HapticFeedbackType): Int? = when (kind) {
    HapticFeedbackType.SegmentFrequentTick -> VibrationEffect.EFFECT_TICK
    HapticFeedbackType.GestureThresholdActivate -> VibrationEffect.EFFECT_TICK
    HapticFeedbackType.SegmentTick -> VibrationEffect.EFFECT_CLICK
    HapticFeedbackType.Confirm -> VibrationEffect.EFFECT_CLICK
    else -> null
}
