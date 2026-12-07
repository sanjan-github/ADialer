package com.adialer.app.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adialer.app.ADialerApplication
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.ScheduleType
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Handles external +2s Dispatch Watchdog (if BAL/OEM blocked CallDispatchActivity)
 * and +20s Fallback Timeout (when CallMonitorService FGS could not start).
 */
class DispatchWatchdogReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != PendingIntentFactory.ACTION_DISPATCH_WATCHDOG &&
            action != PendingIntentFactory.ACTION_FALLBACK_TIMEOUT
        ) {
            return
        }

        val scheduleId = intent.getLongExtra(PendingIntentFactory.EXTRA_SCHEDULE_ID, -1L)
        val attemptId = intent.getLongExtra(PendingIntentFactory.EXTRA_ATTEMPT_ID, -1L)
        val attemptNumber = intent.getIntExtra(PendingIntentFactory.EXTRA_ATTEMPT_NUMBER, 1)
        if (scheduleId <= 0L || attemptId <= 0L) return

        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.applicationScope.launch {
            try {
                withTimeout(8_000L) {
                    val scheduleDao = container.database.scheduleDao()
                    val attemptDao = container.database.callAttemptDao()

                    when (action) {
                        PendingIntentFactory.ACTION_DISPATCH_WATCHDOG -> {
                            val schedule = scheduleDao.getById(scheduleId)
                            val attempt = attemptDao.getById(attemptId)
                            if (schedule != null &&
                                schedule.status == com.adialer.app.domain.ScheduleStatus.ACTIVE &&
                                attempt != null &&
                                attempt.outcome == CallAttemptOutcome.PENDING
                            ) {
                                if (schedule.taskType == ScheduleType.SMS) {
                                    container.scheduleEngine.logDiagnostic(
                                        scheduleId,
                                        attemptNumber,
                                        "WATCHDOG",
                                        "SMS dispatch alarm delayed past 2s; dispatching via background watchdog"
                                    )
                                    container.smsDispatchCoordinator.dispatchScheduledSms(
                                        scheduleId = scheduleId,
                                        requestedAttemptId = attemptId
                                    )
                                } else {
                                    container.scheduleEngine.logDiagnostic(
                                        scheduleId,
                                        attemptNumber,
                                        "WATCHDOG",
                                        "Dial screen did not open within 2s; posting lockscreen alert"
                                    )
                                    container.notificationHelper.showWatchdogFsiAlert(
                                        schedule = schedule,
                                        attemptId = attemptId,
                                        attemptNumber = attemptNumber
                                    )
                                }
                            }
                        }

                        PendingIntentFactory.ACTION_FALLBACK_TIMEOUT -> {
                            val attempt = attemptDao.getById(attemptId)
                            if (attempt != null && attempt.outcome == CallAttemptOutcome.SENDING) {
                                container.smsDispatchCoordinator.onSmsTimeout(scheduleId, attemptId)
                            } else if (attempt != null && attempt.outcome == CallAttemptOutcome.DIALING) {
                                if (container.callPlacer.isLineBusy()) {
                                    // Call is still active past 20s; re-defer fallback check without cutting off call
                                    val nextCheck = container.clock.nowMillis() + 20_000L
                                    container.alarmScheduler.scheduleFallbackTimeout(
                                        scheduleId,
                                        attemptId,
                                        attemptNumber,
                                        nextCheck
                                    )
                                    container.scheduleEngine.logDiagnostic(
                                        scheduleId,
                                        attemptNumber,
                                        "FALLBACK",
                                        "Call still active at 20s fallback check; extending +20s"
                                    )
                                } else if (container.scheduleEngine.tryClaimForEvaluation(attemptId)) {
                                    val (matchedId, matchedDuration) = container.lookupAttemptCallLog(
                                        attempt = attempt,
                                        scheduleId = scheduleId
                                    )
                                    val outcome = when {
                                        matchedDuration == null -> CallAttemptOutcome.UNKNOWN_CALL_LOG
                                        matchedDuration > 0L -> CallAttemptOutcome.ANSWERED_LIKELY
                                        else -> CallAttemptOutcome.UNANSWERED_OR_BUSY
                                    }
                                    container.scheduleEngine.finishEvaluationAndAdvance(
                                        attemptId = attemptId,
                                        outcome = outcome,
                                        endedAtMillis = container.clock.nowMillis(),
                                        durationSeconds = matchedDuration,
                                        matchedCallLogId = matchedId,
                                        errorDetail = "Evaluated via 20s fallback timeout"
                                    )
                                }
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
