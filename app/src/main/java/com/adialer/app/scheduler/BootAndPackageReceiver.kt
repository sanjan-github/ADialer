package com.adialer.app.scheduler

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.adialer.app.ADialerApplication
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Restores active schedules and sweeps orphaned DIALING/EVALUATING attempts after
 * reboot (BOOT_COMPLETED post-CE-unlock), package replacement, time/timezone shifts,
 * or Exact Alarm permission changes.
 */
class BootAndPackageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return

        val app = context.applicationContext as? ADialerApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        val isProcessRestart = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED

        container.applicationScope.launch {
            try {
                withTimeout(8_000L) {
                    container.scheduleEngine.recoverAndRehydrateOnSystemEvent(
                        eventName = action,
                        isProcessRestart = isProcessRestart,
                        callLogMatchLookup = { attempt, schedule ->
                            container.lookupAttemptCallLog(attempt, schedule.id)
                        }
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val ALLOWED_ACTIONS = buildSet {
            add(Intent.ACTION_BOOT_COMPLETED)
            add(Intent.ACTION_MY_PACKAGE_REPLACED)
            add(Intent.ACTION_TIME_CHANGED)
            add(Intent.ACTION_TIMEZONE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
            }
        }
    }
}
