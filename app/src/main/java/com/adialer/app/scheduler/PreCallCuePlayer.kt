package com.adialer.app.scheduler

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Plays a short pre-call alert tone and haptic pulse during the Cancel Shield window.
 */
class PreCallCuePlayer(private val context: Context) {

    fun playAlertCue() {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
            // Release after brief delay asynchronously or rely on short duration cleanup
            android.os.Handler(context.mainLooper).postDelayed({
                runCatching { toneGen.release() }
            }, 450L)
        } catch (_: RuntimeException) {
            // Audio HAL unavailable or DND/ringer restricted
        }

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(250L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: SecurityException) {
            // Ignore missing vibration capability
        }
    }
}

/**
 * Abstraction for starting the foreground CallMonitorService (wired in Phase 3).
 */
interface CallMonitorGateway {
    fun startMonitoring(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        totalCalls: Int,
        contactLabel: String,
        targetNumber: String,
        placedAtMillis: Long,
        speakerphoneEnabled: Boolean
    ): Boolean

    fun isMonitoringAttempt(attemptId: Long): Boolean
}

object NoOpCallMonitorGateway : CallMonitorGateway {
    override fun startMonitoring(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        totalCalls: Int,
        contactLabel: String,
        targetNumber: String,
        placedAtMillis: Long,
        speakerphoneEnabled: Boolean
    ): Boolean = false

    override fun isMonitoringAttempt(attemptId: Long): Boolean = false
}
