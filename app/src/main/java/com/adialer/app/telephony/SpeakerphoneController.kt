package com.adialer.app.telephony

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Best-effort speakerphone routing helper for cellular calls without ROLE_DIALER.
 * Checks return values on API 31+ so denied OEM routing is visible in diagnostics.
 */
object SpeakerphoneController {

    fun enableSpeakerphone(context: Context): Result<Boolean> {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return Result.failure(IllegalStateException("AudioManager unavailable"))

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?: return Result.success(false)
                val accepted = am.setCommunicationDevice(speaker)
                Result.success(accepted)
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = true
                @Suppress("DEPRECATION")
                Result.success(am.isSpeakerphoneOn)
            }
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }

    fun clearSpeakerphone(context: Context) {
        val am = context.getSystemService(AudioManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
        } catch (_: SecurityException) {
            // Ignore cleanup exceptions on exit
        } catch (_: IllegalArgumentException) {
            // Ignore cleanup exceptions on exit
        }
    }
}
