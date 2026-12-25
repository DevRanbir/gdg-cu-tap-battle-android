package org.gdgcu.tapbattle.ui

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * One firm buzz per tap. It is long and strong enough for ordinary phone motors, and marked as game
 * feedback so the system's keyboard and touch-feedback setting does not silence it; the app has its
 * own switch.
 */
class TapBuzz(context: Context) {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val effect = VibrationEffect.createOneShot(
        35, if (vibrator?.hasAmplitudeControl() == true) 255 else VibrationEffect.DEFAULT_AMPLITUDE,
    )

    fun play() {
        val motor = vibrator?.takeIf { it.hasVibrator() } ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            motor.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            @Suppress("DEPRECATION")
            motor.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
        }
    }
}

@Composable
fun rememberTapBuzz(): TapBuzz {
    val context = LocalContext.current
    return remember(context) { TapBuzz(context) }
}
