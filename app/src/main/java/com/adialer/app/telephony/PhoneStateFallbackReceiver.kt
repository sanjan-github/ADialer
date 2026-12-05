package com.adialer.app.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.adialer.app.ADialerApplication
import com.adialer.app.domain.CallAttemptOutcome
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Manifest PHONE_STATE fallback invoked whenever CallMonitorService is NOT actively
 * monitoring an in-flight attempt (no blind >5s delay, so fast <5s rejects still advance).
 */
class PhoneStateFallbackReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_IDLE) return

        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.applicationScope.launch {
            try {
                withTimeout(7_500L) {
                    val attempt = container.database.callAttemptDao().getLatestDialingAttempt()
                        ?: return@withTimeout
                    if (container.callMonitorGateway.isMonitoringAttempt(attempt.id)) {
                        return@withTimeout
                    }
                    val schedule = container.database.scheduleDao().getById(attempt.scheduleId)
                        ?: return@withTimeout
                    if (!container.scheduleEngine.tryClaimForEvaluation(attempt.id)) {
                        return@withTimeout
                    }

                    val placedAt = attempt.placedAtMillis ?: container.clock.nowMillis()
                    val pollResult = container.callLogHelper.pollForAttemptOutcome(
                        targetNumber = schedule.phoneNumberNormalized,
                        placedAtMillis = placedAt,
                        maxPollAttempts = 10
                    )
                    val endedAt = container.clock.nowMillis()
                    val (outcome, dur, logId, detail) = when (pollResult) {
                        is CallLogPollResult.Matched -> {
                            val d = pollResult.entry.durationSeconds
                            val o = if (d > 0L) CallAttemptOutcome.ANSWERED_LIKELY else CallAttemptOutcome.UNANSWERED_OR_BUSY
                            Quad(o, d, pollResult.entry.id, "Evaluated by PHONE_STATE fallback")
                        }
                        CallLogPollResult.NotFound -> Quad(
                            CallAttemptOutcome.UNKNOWN_CALL_LOG,
                            null,
                            null,
                            "Fallback CallLog unmatched"
                        )
                        CallLogPollResult.PermissionMissing -> Quad(
                            CallAttemptOutcome.UNKNOWN_CALL_LOG,
                            null,
                            null,
                            "READ_CALL_LOG permission missing (fallback)"
                        )
                    }
                    container.scheduleEngine.finishEvaluationAndAdvance(
                        attemptId = attempt.id,
                        outcome = outcome,
                        endedAtMillis = endedAt,
                        durationSeconds = dur,
                        matchedCallLogId = logId,
                        errorDetail = detail
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private data class Quad(
        val outcome: CallAttemptOutcome,
        val dur: Long?,
        val logId: Long?,
        val detail: String
    )
}
