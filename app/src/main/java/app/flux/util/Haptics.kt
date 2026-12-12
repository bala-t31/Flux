package app.flux.util

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import app.flux.data.HapticsConfig

/**
 * Crisp "tap" haptics only. Never Vibrator.vibrate(ms) — that's the cheap buzz.
 * View haptic constants respect the user's system haptic setting and use the
 * phone's tuned click waveforms.
 */
class Haptics(private val view: View) {

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            view.context.getSystemService(Vibrator::class.java)
        }

    /** Phones with real haptic engines support composed primitives. */
    private val hasCrispMotor: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) == true

    private val enabled: Boolean get() = HapticsConfig.enabled

    /** Tab switch, picker step. */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    /** Button tap. */
    fun click() = perform(HapticFeedbackConstants.CONTEXT_CLICK)

    fun toggle(on: Boolean) = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else HapticFeedbackConstants.CONTEXT_CLICK
    )

    /** Each step of a slider. */
    fun segment() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_TICK
        else HapticFeedbackConstants.CLOCK_TICK
    )

    fun confirm() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.CONTEXT_CLICK
    )

    fun reject() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS
    )

    /** Signature moment: a soft double-tap when a charger is connected. */
    fun chargerConnected() {
        if (!enabled) return
        val v = vibrator
        if (hasCrispMotor && v != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            v.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.45f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 70)
                    .compose()
            )
        } else {
            confirm()
        }
    }

    private fun perform(constant: Int) {
        if (enabled) view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
