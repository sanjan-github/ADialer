package com.adialer.app.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adialer.app.ADialerApplication
import com.adialer.app.scheduler.PendingIntentFactory
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Captures per-part SMS_SENT and SMS_DELIVERED carrier callbacks asynchronously.
 */
class SmsReceiptReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isDelivery = when (action) {
            PendingIntentFactory.ACTION_SMS_SENT -> false
            PendingIntentFactory.ACTION_SMS_DELIVERED -> true
            else -> return
        }

        val scheduleId = intent.getLongExtra(PendingIntentFactory.EXTRA_SCHEDULE_ID, -1L)
        val attemptId = intent.getLongExtra(PendingIntentFactory.EXTRA_ATTEMPT_ID, -1L)
        val partIndex = intent.getIntExtra(PendingIntentFactory.EXTRA_PART_INDEX, -1)
        if (scheduleId <= 0L || attemptId <= 0L || partIndex < 0) return

        val callbackResultCode = resultCode
        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.applicationScope.launch {
            try {
                withTimeout(8_000L) {
                    container.smsDispatchCoordinator.onSmsReceipt(
                        scheduleId = scheduleId,
                        attemptId = attemptId,
                        partIndex = partIndex,
                        isDelivery = isDelivery,
                        resultCode = callbackResultCode
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
