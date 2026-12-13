package com.example.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ScannerFeedback {

    suspend fun playApproved(context: Context, sound: Boolean, haptic: Boolean) {
        if (haptic) vibratePattern(context, longArrayOf(0, 45))
        if (sound) playTone(ToneGenerator.TONE_PROP_ACK, 160)
    }

    suspend fun playCooldownWarning(context: Context, sound: Boolean, haptic: Boolean) {
        if (haptic) vibratePattern(context, longArrayOf(0, 90, 70, 140))
        if (sound) playTone(ToneGenerator.TONE_PROP_NACK, 260)
    }

    private suspend fun playTone(toneType: Int, durationMs: Int) = withContext(Dispatchers.IO) {
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            generator.startTone(toneType, durationMs)
            Thread.sleep((durationMs + 40).toLong())
            generator.release()
        }
    }

    private fun vibratePattern(context: Context, timings: LongArray) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (timings.size == 2) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(timings[1], VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }
}
