package com.adialer.app.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adialer.app.ADialerApplication
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Background broadcast entry point for scheduled SMS dispatches so messages
 * send silently without waking the screen or launching any full-screen activity.
 */
class SmsDispatchReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PendingIntentFactory.ACTION_DISPATCH_SMS) return
        val scheduleId = intent.getLongExtra(PendingIntentFactory.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return
        val attemptId = intent.getLongExtra(PendingIntentFactory.EXTRA_ATTEMPT_ID, -1L)

        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.applicationScope.launch {
            try {
                withTimeout(8_000L) {
                    container.smsDispatchCoordinator.dispatchScheduledSms(
                        scheduleId = scheduleId,
                        requestedAttemptId = attemptId.takeIf { it > 0L }
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
