package io.github.ezio4518.questline.feature.components

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/** What the user feels. Before Android 11, Compose asks only for kinds that every phone plays. */
@Composable
internal fun phoneHaptics(): HapticFeedback {
    val context = LocalContext.current
    val system = LocalHapticFeedback.current
    return remember(context, system) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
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
@RequiresApi(Build.VERSION_CODES.R)
private class PhoneHaptics(private val context: Context, private val system: HapticFeedback) :
    HapticFeedback {
    private val vibrator = context.getSystemService(Vibrator::class.java)

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val effect = effectFor(hapticFeedbackType)
        if (vibrator == null || effect == null) {
            system.performHapticFeedback(hapticFeedbackType)
        } else {
            vibrator.playForTouch(VibrationEffect.createPredefined(effect))
        }
    }

    @Suppress("DEPRECATION") // Android 12 and older have nothing newer.
    private fun Vibrator.playForTouch(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else if (context.isTouchFeedbackOn()) {
            val usage = AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
            vibrate(effect, AudioAttributes.Builder().setUsage(usage).build())
        }
    }
}

/** Before Android 13, the system leaves this switch to the app that vibrates by itself. */
@Suppress("DEPRECATION")
private fun Context.isTouchFeedbackOn() =
    Settings.System.getInt(contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0) != 0

/**
 * Only for the kinds that the app uses. The others go to the system, and a Samsung phone may stay
 * silent for the newer ones of them, such as [HapticFeedbackType.Reject].
 */
internal fun effectFor(kind: HapticFeedbackType): Int? = when (kind) {
    HapticFeedbackType.SegmentFrequentTick -> VibrationEffect.EFFECT_TICK
    HapticFeedbackType.GestureThresholdActivate -> VibrationEffect.EFFECT_TICK
    HapticFeedbackType.SegmentTick -> VibrationEffect.EFFECT_CLICK
    HapticFeedbackType.Confirm -> VibrationEffect.EFFECT_CLICK
    else -> null
}
