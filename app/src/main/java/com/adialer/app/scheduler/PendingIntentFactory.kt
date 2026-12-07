package com.adialer.app.scheduler

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.adialer.app.ui.CallDispatchActivity
import com.adialer.app.ui.MainActivity

/**
 * Generates namespaced, collision-free PendingIntents across all ADialer triggers.
 * Every PendingIntent uses FLAG_IMMUTABLE, explicit Component, adialer:// URI, and
 * deterministic requestCode offsets so AlarmManager cancellations match reliably.
 */
object PendingIntentFactory {

    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_ATTEMPT_ID = "extra_attempt_id"
    const val EXTRA_ATTEMPT_NUMBER = "extra_attempt_number"
    const val EXTRA_SKIP_SHIELD = "extra_skip_shield"
    const val EXTRA_OPEN_READINESS = "extra_open_readiness"
    const val EXTRA_PART_INDEX = "extra_part_index"
    const val EXTRA_PART_COUNT = "extra_part_count"

    const val ACTION_DISPATCH_CALL = "com.adialer.app.ACTION_DISPATCH_CALL"
    const val ACTION_DISPATCH_SMS = "com.adialer.app.ACTION_DISPATCH_SMS"
    const val ACTION_DISPATCH_WATCHDOG = "com.adialer.app.ACTION_DISPATCH_WATCHDOG"
    const val ACTION_FALLBACK_TIMEOUT = "com.adialer.app.ACTION_FALLBACK_TIMEOUT"
    const val ACTION_SEND_NOW = "com.adialer.app.ACTION_SEND_NOW"
    const val ACTION_SKIP_NEXT = "com.adialer.app.ACTION_SKIP_NEXT"
    const val ACTION_STOP_SEQUENCE = "com.adialer.app.ACTION_STOP_SEQUENCE"
    const val ACTION_SMS_SENT = "com.adialer.app.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.adialer.app.ACTION_SMS_DELIVERED"

    const val KIND_ALARM_CLOCK = 1
    const val KIND_WATCHDOG = 2
    const val KIND_SHOW_MAIN = 3
    const val KIND_SHADE_CALL_NOW = 4
    const val KIND_SHADE_SKIP = 5
    const val KIND_SHADE_STOP = 6
    const val KIND_FALLBACK_TIMEOUT = 7
    const val KIND_SMS_DISPATCH = 8
    const val KIND_SHADE_SEND_NOW = 9

    fun requestCode(scheduleId: Long, kindOffset: Int): Int =
        ((scheduleId % 50_000_000L).toInt() * 20) + kindOffset

    fun smsReceiptRequestCode(attemptId: Long, partIndex: Int, isDelivery: Boolean): Int {
        val boundedAttempt = (attemptId.coerceAtLeast(0L) % 1_000_000L).toInt()
        val boundedPart = partIndex.coerceIn(0, 499)
        val slot = (boundedAttempt * 1000) + (boundedPart * 2) + if (isDelivery) 1 else 0
        return -(slot + 1000)
    }

    fun scheduleUri(scheduleId: Long, kindName: String): Uri =
        "adialer://schedule/$scheduleId/$kindName".toUri()

    fun createDispatchActivityPendingIntent(
        context: Context,
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        skipShield: Boolean,
        kindOffset: Int = KIND_ALARM_CLOCK
    ): PendingIntent {
        val kindName = if (kindOffset == KIND_SHADE_CALL_NOW) "shade_call_now" else "alarm_clock"
        val intent = Intent(context, CallDispatchActivity::class.java).apply {
            action = ACTION_DISPATCH_CALL
            data = scheduleUri(scheduleId, kindName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
            putExtra(EXTRA_ATTEMPT_NUMBER, attemptNumber)
            putExtra(EXTRA_SKIP_SHIELD, skipShield)
        }
        val balOptions = creatorBalAllowedBundle()
        return PendingIntent.getActivity(
            context,
            requestCode(scheduleId, kindOffset),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            balOptions
        )
    }

    fun createShowMainPendingIntent(
        context: Context,
        scheduleId: Long,
        openReadiness: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = scheduleUri(scheduleId, if (openReadiness) "readiness" else "show_main")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_OPEN_READINESS, openReadiness)
        }
        return PendingIntent.getActivity(
            context,
            requestCode(scheduleId, KIND_SHOW_MAIN),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createWatchdogPendingIntent(
        context: Context,
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int
    ): PendingIntent {
        val intent = Intent(context, DispatchWatchdogReceiver::class.java).apply {
            action = ACTION_DISPATCH_WATCHDOG
            data = scheduleUri(scheduleId, "watchdog")
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
            putExtra(EXTRA_ATTEMPT_NUMBER, attemptNumber)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(scheduleId, KIND_WATCHDOG),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createFallbackTimeoutPendingIntent(
        context: Context,
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int
    ): PendingIntent {
        val intent = Intent(context, DispatchWatchdogReceiver::class.java).apply {
            action = ACTION_FALLBACK_TIMEOUT
            data = scheduleUri(scheduleId, "fallback_timeout")
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
            putExtra(EXTRA_ATTEMPT_NUMBER, attemptNumber)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(scheduleId, KIND_FALLBACK_TIMEOUT),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createShadeActionPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        attemptId: Long,
        actionName: String,
        kindOffset: Int
    ): PendingIntent {
        val kindName = when (kindOffset) {
            KIND_SHADE_SKIP -> "shade_skip"
            KIND_SHADE_SEND_NOW -> "shade_send_now"
            else -> "shade_stop"
        }
        val intent = Intent(context, receiverClass).apply {
            action = actionName
            data = scheduleUri(scheduleId, kindName)
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(scheduleId, kindOffset),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createSmsDispatchPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int
    ): PendingIntent {
        val intent = Intent(context, receiverClass).apply {
            action = ACTION_DISPATCH_SMS
            data = scheduleUri(scheduleId, "sms_dispatch")
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
            putExtra(EXTRA_ATTEMPT_NUMBER, attemptNumber)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(scheduleId, KIND_SMS_DISPATCH),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun findExistingSmsDispatchPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long
    ): PendingIntent? = findExistingBroadcastPendingIntent(
        context = context,
        receiverClass = receiverClass,
        scheduleId = scheduleId,
        actionName = ACTION_DISPATCH_SMS,
        kindName = "sms_dispatch",
        kindOffset = KIND_SMS_DISPATCH
    )

    fun createSmsSentPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        attemptId: Long,
        partIndex: Int,
        partCount: Int
    ): PendingIntent = createSmsReceiptPendingIntent(
        context = context,
        receiverClass = receiverClass,
        scheduleId = scheduleId,
        attemptId = attemptId,
        partIndex = partIndex,
        partCount = partCount,
        isDelivery = false
    )

    fun createSmsDeliveryPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        attemptId: Long,
        partIndex: Int,
        partCount: Int
    ): PendingIntent = createSmsReceiptPendingIntent(
        context = context,
        receiverClass = receiverClass,
        scheduleId = scheduleId,
        attemptId = attemptId,
        partIndex = partIndex,
        partCount = partCount,
        isDelivery = true
    )

    private fun createSmsReceiptPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        attemptId: Long,
        partIndex: Int,
        partCount: Int,
        isDelivery: Boolean
    ): PendingIntent {
        val actionName = if (isDelivery) ACTION_SMS_DELIVERED else ACTION_SMS_SENT
        val kindTag = if (isDelivery) "sms_delivered" else "sms_sent"
        val intent = Intent(context, receiverClass).apply {
            action = actionName
            data = "adialer://$kindTag/$scheduleId/$attemptId/$partIndex".toUri()
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_ATTEMPT_ID, attemptId)
            putExtra(EXTRA_PART_INDEX, partIndex)
            putExtra(EXTRA_PART_COUNT, partCount)
        }
        return PendingIntent.getBroadcast(
            context,
            smsReceiptRequestCode(attemptId, partIndex, isDelivery),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun findExistingBroadcastPendingIntent(
        context: Context,
        receiverClass: Class<*>,
        scheduleId: Long,
        actionName: String,
        kindName: String,
        kindOffset: Int
    ): PendingIntent? {
        val intent = Intent(context, receiverClass).apply {
            action = actionName
            data = scheduleUri(scheduleId, kindName)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(scheduleId, kindOffset),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun findExistingDispatchActivityPendingIntent(
        context: Context,
        scheduleId: Long
    ): PendingIntent? {
        val intent = Intent(context, CallDispatchActivity::class.java).apply {
            action = ACTION_DISPATCH_CALL
            data = scheduleUri(scheduleId, "alarm_clock")
        }
        return PendingIntent.getActivity(
            context,
            requestCode(scheduleId, KIND_ALARM_CLOCK),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun creatorBalAllowedBundle() = when {
        Build.VERSION.SDK_INT >= 36 -> ActivityOptions.makeBasic().apply {
            setPendingIntentCreatorBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            )
        }.toBundle()

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ActivityOptions.makeBasic().apply {
            @Suppress("DEPRECATION")
            setPendingIntentCreatorBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }.toBundle()

        else -> null
    }
}
