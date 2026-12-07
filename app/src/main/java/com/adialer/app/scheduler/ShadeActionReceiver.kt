package com.adialer.app.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adialer.app.ADialerApplication
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Handles Skip Next and Stop Sequence buttons from persistent countdown notifications.
 * Note: Call Now bypasses this receiver and targets CallDispatchActivity directly (no trampoline).
 */
class ShadeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != PendingIntentFactory.ACTION_SKIP_NEXT &&
            action != PendingIntentFactory.ACTION_STOP_SEQUENCE &&
            action != PendingIntentFactory.ACTION_SEND_NOW
        ) {
            return
        }
        val scheduleId = intent.getLongExtra(PendingIntentFactory.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.applicationScope.launch {
            try {
                withTimeout(8_000L) {
                    val existing = container.database.scheduleDao().getById(scheduleId)
                    if (existing == null || existing.status.isTerminal) {
                        container.notificationHelper.cancelCountdown(scheduleId)
                        container.alarmScheduler.cancelScheduleAlarms(scheduleId)
                        return@withTimeout
                    }
                    when (action) {
                        PendingIntentFactory.ACTION_SEND_NOW -> {
                            container.smsDispatchCoordinator.dispatchScheduledSms(
                                scheduleId = scheduleId,
                                requestedAttemptId = null
                            )
                        }
                        PendingIntentFactory.ACTION_SKIP_NEXT -> {
                            container.scheduleEngine.skipAttempt(scheduleId)
                        }
                        PendingIntentFactory.ACTION_STOP_SEQUENCE -> {
                            container.scheduleEngine.stopSequence(scheduleId, "Stopped from notification shade")
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
