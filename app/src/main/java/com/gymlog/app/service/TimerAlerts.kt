package com.gymlog.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.net.toUri
import com.gymlog.app.data.AlertSound

// What the workout timer does when it reaches zero, for rest and for holds alike.

/**
 * A short double buzz. Marked as an alarm: the system drops ordinary vibrations from an app that
 * isn't on screen, and the user switching apps during rest is exactly when this has to come through.
 */
fun vibrateTimerDone(context: Context) {
    try {
        val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    } catch (_: Exception) {
        // Vibration not available
    }
}

/**
 * Plays [sound] and returns it so the caller can stop it, or null if it can't be played.
 *
 * It normally plays as a notification, so it follows the ringer mode (quiet on silent/vibrate) and
 * the notification volume. With [ignoreSilentMode] it plays as an alarm, which the ringer mode
 * doesn't silence, at the alarm volume.
 */
fun playAlertSound(context: Context, sound: AlertSound, ignoreSilentMode: Boolean): Ringtone? = try {
    val uri = sound.raw?.let { "android.resource://${context.packageName}/$it".toUri() }
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    uri?.let {
        RingtoneManager.getRingtone(context, it)?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(if (ignoreSilentMode) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            play()
        }
    }
} catch (_: Exception) {
    null
}
