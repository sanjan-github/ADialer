package com.adialer.app.scheduler

import android.app.AlarmManager
import android.content.Context
import android.os.Build

interface AlarmGateway {
    fun canScheduleExactAlarms(): Boolean
    fun scheduleDispatch(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ): Boolean

    fun scheduleSmsDispatch(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ): Boolean

    fun scheduleFallbackTimeout(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    )

    fun cancelScheduleAlarms(scheduleId: Long)
    fun cancelDispatchAndWatchdog(scheduleId: Long)
}

class AndroidAlarmScheduler(
    private val context: Context,
    private val smsDispatchReceiverClass: Class<*>? = null
) : AlarmGateway {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun scheduleDispatch(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ): Boolean {
        val am = alarmManager ?: return false
        if (!canScheduleExactAlarms()) return false

        val showPi = PendingIntentFactory.createShowMainPendingIntent(context, scheduleId)
        val dispatchPi = PendingIntentFactory.createDispatchActivityPendingIntent(
            context = context,
            scheduleId = scheduleId,
            attemptId = attemptId,
            attemptNumber = attemptNumber,
            skipShield = false,
            kindOffset = PendingIntentFactory.KIND_ALARM_CLOCK
        )
        val watchdogPi = PendingIntentFactory.createWatchdogPendingIntent(
            context = context,
            scheduleId = scheduleId,
            attemptId = attemptId,
            attemptNumber = attemptNumber
        )

        return try {
            am.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                dispatchPi
            )
            am.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis + WATCHDOG_DELAY_MILLIS,
                watchdogPi
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun scheduleSmsDispatch(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ): Boolean {
        val receiverClass = smsDispatchReceiverClass ?: return false
        val am = alarmManager ?: return false
        if (!canScheduleExactAlarms()) return false

        val showPi = PendingIntentFactory.createShowMainPendingIntent(context, scheduleId)
        val dispatchSmsPi = PendingIntentFactory.createSmsDispatchPendingIntent(
            context = context,
            receiverClass = receiverClass,
            scheduleId = scheduleId,
            attemptId = attemptId,
            attemptNumber = attemptNumber
        )
        val watchdogPi = PendingIntentFactory.createWatchdogPendingIntent(
            context = context,
            scheduleId = scheduleId,
            attemptId = attemptId,
            attemptNumber = attemptNumber
        )

        return try {
            am.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                dispatchSmsPi
            )
            am.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis + WATCHDOG_DELAY_MILLIS,
                watchdogPi
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun scheduleFallbackTimeout(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ) {
        val am = alarmManager ?: return
        val timeoutPi = PendingIntentFactory.createFallbackTimeoutPendingIntent(
            context = context,
            scheduleId = scheduleId,
            attemptId = attemptId,
            attemptNumber = attemptNumber
        )
        try {
            if (canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, timeoutPi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, timeoutPi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, timeoutPi)
        }
    }

    override fun cancelDispatchAndWatchdog(scheduleId: Long) {
        val am = alarmManager ?: return
        PendingIntentFactory.findExistingDispatchActivityPendingIntent(context, scheduleId)?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
        smsDispatchReceiverClass?.let { receiver ->
            PendingIntentFactory.findExistingSmsDispatchPendingIntent(context, receiver, scheduleId)?.let { pi ->
                am.cancel(pi)
                pi.cancel()
            }
        }
        PendingIntentFactory.findExistingBroadcastPendingIntent(
            context = context,
            receiverClass = DispatchWatchdogReceiver::class.java,
            scheduleId = scheduleId,
            actionName = PendingIntentFactory.ACTION_DISPATCH_WATCHDOG,
            kindName = "watchdog",
            kindOffset = PendingIntentFactory.KIND_WATCHDOG
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }

    override fun cancelScheduleAlarms(scheduleId: Long) {
        cancelDispatchAndWatchdog(scheduleId)
        val am = alarmManager ?: return
        PendingIntentFactory.findExistingBroadcastPendingIntent(
            context = context,
            receiverClass = DispatchWatchdogReceiver::class.java,
            scheduleId = scheduleId,
            actionName = PendingIntentFactory.ACTION_FALLBACK_TIMEOUT,
            kindName = "fallback_timeout",
            kindOffset = PendingIntentFactory.KIND_FALLBACK_TIMEOUT
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }

    companion object {
        const val WATCHDOG_DELAY_MILLIS = 2_000L
    }
}
