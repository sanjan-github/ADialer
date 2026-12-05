package com.adialer.app.scheduler

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.PhoneValidator

interface ScheduleNotificationGateway {
    fun showCountdown(schedule: ScheduleEntity, attemptNumber: Int)
    fun cancelCountdown(scheduleId: Long)
    fun showWatchdogFsiAlert(schedule: ScheduleEntity, attemptId: Long, attemptNumber: Int)
    fun cancelWatchdogFsiAlert(scheduleId: Long)
    fun showAttentionAlert(scheduleId: Long, title: String, message: String)
}

/**
 * Manages ADialer notifications across partitioned IDs so FGS, Watchdog FSI,
 * Error alerts, and ongoing Countdown shade controls never overwrite one another.
 */
class NotificationHelper(
    private val context: Context,
    private val shadeReceiverClass: Class<*>? = null
) : ScheduleNotificationGateway {

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        val nm = notificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_COUNTDOWN,
                "Scheduled Call Countdowns",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing countdown and quick controls for active call schedules"
            },
            NotificationChannel(
                CHANNEL_MONITOR,
                "Active Call Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors active scheduled call completion"
            },
            NotificationChannel(
                CHANNEL_WATCHDOG_FSI,
                "Scheduled Call Wake Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority lockscreen wake alert when a scheduled call fires"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(
                CHANNEL_ALERTS,
                "Schedule Warnings & Permissions",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when permissions or OEM settings block a scheduled call"
            }
        )
        nm.createNotificationChannels(channels)
    }

    override fun showCountdown(schedule: ScheduleEntity, attemptNumber: Int) {
        val triggerAt = schedule.nextTriggerAtMillis ?: return
        if (!canPostNotifications()) return
        ensureChannels()

        val label = schedule.contactName?.takeIf { it.isNotBlank() }
            ?: PhoneValidator.maskPhoneNumber(schedule.phoneNumberNormalized)
        val openAppPi = PendingIntentFactory.createShowMainPendingIntent(context, schedule.id)

        val builder = NotificationCompat.Builder(context, CHANNEL_COUNTDOWN)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("Calling $label (Attempt $attemptNumber/${schedule.totalCalls})")
            .setContentText("Next call scheduled")
            .setWhen(triggerAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPi)

        // Direct Activity PendingIntent for Call Now (avoids Android 12+ trampoline block)
        val callNowPi = PendingIntentFactory.createDispatchActivityPendingIntent(
            context = context,
            scheduleId = schedule.id,
            attemptId = 0L, // resolved dynamically by CallDispatchActivity from latest PENDING attempt
            attemptNumber = attemptNumber,
            skipShield = true,
            kindOffset = PendingIntentFactory.KIND_SHADE_CALL_NOW
        )
        builder.addAction(android.R.drawable.sym_action_call, "Call Now", callNowPi)

        shadeReceiverClass?.let { receiver ->
            val skipPi = PendingIntentFactory.createShadeActionPendingIntent(
                context = context,
                receiverClass = receiver,
                scheduleId = schedule.id,
                attemptId = 0L,
                actionName = PendingIntentFactory.ACTION_SKIP_NEXT,
                kindOffset = PendingIntentFactory.KIND_SHADE_SKIP
            )
            val stopPi = PendingIntentFactory.createShadeActionPendingIntent(
                context = context,
                receiverClass = receiver,
                scheduleId = schedule.id,
                attemptId = 0L,
                actionName = PendingIntentFactory.ACTION_STOP_SEQUENCE,
                kindOffset = PendingIntentFactory.KIND_SHADE_STOP
            )
            builder.addAction(android.R.drawable.ic_media_next, "Skip Next", skipPi)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi)
        }

        safeNotify(countdownNotificationId(schedule.id), builder.build())
    }

    override fun cancelCountdown(scheduleId: Long) {
        notificationManager?.cancel(countdownNotificationId(scheduleId))
    }

    override fun showWatchdogFsiAlert(
        schedule: ScheduleEntity,
        attemptId: Long,
        attemptNumber: Int
    ) {
        if (!canPostNotifications()) return
        ensureChannels()

        val label = schedule.contactName?.takeIf { it.isNotBlank() }
            ?: PhoneValidator.maskPhoneNumber(schedule.phoneNumberNormalized)
        val dispatchPi = PendingIntentFactory.createDispatchActivityPendingIntent(
            context = context,
            scheduleId = schedule.id,
            attemptId = attemptId,
            attemptNumber = attemptNumber,
            skipShield = false,
            kindOffset = PendingIntentFactory.KIND_ALARM_CLOCK
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_WATCHDOG_FSI)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("Scheduled Call Ready: $label")
            .setContentText("Attempt $attemptNumber/${schedule.totalCalls} — tap to open dial shield")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(dispatchPi)
            .setFullScreenIntent(dispatchPi, true)

        safeNotify(watchdogNotificationId(schedule.id), builder.build())
    }

    override fun cancelWatchdogFsiAlert(scheduleId: Long) {
        notificationManager?.cancel(watchdogNotificationId(scheduleId))
    }

    override fun showAttentionAlert(scheduleId: Long, title: String, message: String) {
        if (!canPostNotifications()) return
        ensureChannels()
        val readinessPi = PendingIntentFactory.createShowMainPendingIntent(
            context = context,
            scheduleId = scheduleId,
            openReadiness = true
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(readinessPi)
            .build()

        safeNotify(alertNotificationId(scheduleId), notification)
    }

    fun buildMonitorServiceNotification(
        contactLabel: String,
        attemptNumber: Int,
        totalCalls: Int,
        scheduleId: Long
    ): Notification {
        ensureChannels()
        val openAppPi = PendingIntentFactory.createShowMainPendingIntent(context, scheduleId)
        val builder = NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("Monitoring call to $contactLabel")
            .setContentText("Attempt $attemptNumber/$totalCalls in progress")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPi)

        shadeReceiverClass?.let { receiver ->
            val stopPi = PendingIntentFactory.createShadeActionPendingIntent(
                context = context,
                receiverClass = receiver,
                scheduleId = scheduleId,
                attemptId = 0L,
                actionName = PendingIntentFactory.ACTION_STOP_SEQUENCE,
                kindOffset = PendingIntentFactory.KIND_SHADE_STOP
            )
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Sequence", stopPi)
        }
        return builder.build()
    }

    fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun safeNotify(id: Int, notification: Notification) {
        try {
            notificationManager?.notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied/revoked mid-flight; ignore safely
        }
    }

    companion object {
        const val CHANNEL_COUNTDOWN = "adialer_countdown"
        const val CHANNEL_MONITOR = "adialer_monitor"
        const val CHANNEL_WATCHDOG_FSI = "adialer_watchdog_fsi"
        const val CHANNEL_ALERTS = "adialer_alerts"

        const val MONITOR_FGS_NOTIFICATION_ID = 900_001

        fun countdownNotificationId(scheduleId: Long): Int =
            ((scheduleId % 899_998L).toInt() + 1)

        fun watchdogNotificationId(scheduleId: Long): Int =
            1_000_000 + countdownNotificationId(scheduleId)

        fun alertNotificationId(scheduleId: Long): Int =
            2_000_000 + countdownNotificationId(scheduleId)
    }
}
