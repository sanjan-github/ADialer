package com.adialer.app.telephony

import android.content.Context
import android.os.Build
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.adialer.app.domain.EmergencyNumberChecker
import com.adialer.app.domain.NumberComparator
import com.adialer.app.domain.PhoneValidator

class AndroidEmergencyNumberChecker(
    private val context: Context
) : EmergencyNumberChecker {

    @Suppress("DEPRECATION")
    override fun isEmergencyNumber(number: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val tm = context.getSystemService(TelephonyManager::class.java)
            if (tm != null) {
                try {
                    if (tm.isEmergencyNumber(number)) return true
                } catch (_: SecurityException) {
                    // Fallback below
                } catch (_: IllegalStateException) {
                    // No SIM / telephony service unavailable
                }
            }
        }
        return PhoneNumberUtils.isEmergencyNumber(number)
    }
}

class AndroidNumberComparator(
    private val context: Context
) : NumberComparator {

    override fun areSameNumber(candidate: String, target: String): Boolean {
        val normCandidate = PhoneValidator.normalize(candidate).removePrefix("+")
        val normTarget = PhoneValidator.normalize(target).removePrefix("+")
        if (normCandidate.isEmpty() || normTarget.isEmpty()) return false
        if (normCandidate.length < 7 || normTarget.length < 7) {
            return normCandidate == normTarget
        }
        @Suppress("DEPRECATION")
        return PhoneNumberUtils.compare(context, candidate, target) || normCandidate == normTarget
    }
}
