package com.adialer.app.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.adialer.app.ADialerApplication
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.scheduler.CallMonitorGateway
import com.adialer.app.scheduler.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class AndroidCallMonitorGateway(
    private val context: Context
) : CallMonitorGateway {

    override fun startMonitoring(
        scheduleId: Long,
        attemptId: Long,
        attemptNumber: Int,
        totalCalls: Int,
        contactLabel: String,
        targetNumber: String,
        placedAtMillis: Long,
        speakerphoneEnabled: Boolean
    ): Boolean {
        val intent = Intent(context, CallMonitorService::class.java).apply {
            putExtra(CallMonitorService.EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(CallMonitorService.EXTRA_ATTEMPT_ID, attemptId)
            putExtra(CallMonitorService.EXTRA_ATTEMPT_NUMBER, attemptNumber)
            putExtra(CallMonitorService.EXTRA_TOTAL_CALLS, totalCalls)
            putExtra(CallMonitorService.EXTRA_CONTACT_LABEL, contactLabel)
            putExtra(CallMonitorService.EXTRA_TARGET_NUMBER, targetNumber)
            putExtra(CallMonitorService.EXTRA_PLACED_AT_MILLIS, placedAtMillis)
            putExtra(CallMonitorService.EXTRA_SPEAKERPHONE, speakerphoneEnabled)
        }
        return try {
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                false
            } else if (e is SecurityException || e is IllegalStateException) {
                false
            } else {
                throw e
            }
        }
    }

    override fun isMonitoringAttempt(attemptId: Long): Boolean =
        CallMonitorService.isMonitoringAttempt(attemptId)
}

/**
 * Foreground specialUse service started strictly from foreground CallDispatchActivity.
 * Enforces sawOffhook == true, 15s OFFHOOK timeout watchdog, speakerphone cleanup, and
 * atomic DIALING -> EVALUATING claim before polling CallLog.
 */
class CallMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var offhookWatchdogJob: Job? = null
    private val sawOffhook = AtomicBoolean(false)
    private val handlingTerminal = AtomicBoolean(false)

    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneListener: PhoneStateListener? = null

    private var currentScheduleId: Long = -1L
    private var currentAttemptId: Long = -1L
    private var currentAttemptNumber: Int = 1
    private var currentTargetNumber: String = ""
    private var currentPlacedAtMillis: Long = 0L
    private var speakerphoneRequested: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val scheduleId = intent?.getLongExtra(EXTRA_SCHEDULE_ID, -1L) ?: -1L
        val attemptId = intent?.getLongExtra(EXTRA_ATTEMPT_ID, -1L) ?: -1L
        val attemptNumber = intent?.getIntExtra(EXTRA_ATTEMPT_NUMBER, 1) ?: 1
        val totalCalls = intent?.getIntExtra(EXTRA_TOTAL_CALLS, 1) ?: 1
        val contactLabel = intent?.getStringExtra(EXTRA_CONTACT_LABEL) ?: "Scheduled Call"
        val targetNumber = intent?.getStringExtra(EXTRA_TARGET_NUMBER).orEmpty()
        val placedAtMillis = intent?.getLongExtra(EXTRA_PLACED_AT_MILLIS, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        val speakerphone = intent?.getBooleanExtra(EXTRA_SPEAKERPHONE, false) ?: false

        val container = (applicationContext as ADialerApplication).container
        val fgsNotification = container.notificationHelper.buildMonitorServiceNotification(
            contactLabel = contactLabel,
            attemptNumber = attemptNumber,
            totalCalls = totalCalls,
            scheduleId = scheduleId.coerceAtLeast(1L)
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NotificationHelper.MONITOR_FGS_NOTIFICATION_ID,
                    fgsNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationHelper.MONITOR_FGS_NOTIFICATION_ID, fgsNotification)
            }
        } catch (_: SecurityException) {
            stopCleanly()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            stopCleanly()
            return START_NOT_STICKY
        }

        if (scheduleId <= 0L || attemptId <= 0L || targetNumber.isBlank()) {
            stopCleanly()
            return START_NOT_STICKY
        }

        // Reset per-attempt monitoring state cleanly in case service instance was active
        unregisterTelephonyListener()
        offhookWatchdogJob?.cancel()
        sawOffhook.set(false)
        handlingTerminal.set(false)

        currentScheduleId = scheduleId
        currentAttemptId = attemptId
        currentAttemptNumber = attemptNumber
        currentTargetNumber = targetNumber
        currentPlacedAtMillis = placedAtMillis
        speakerphoneRequested = speakerphone
        activeAttemptId.set(attemptId)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            serviceScope.launch {
                container.scheduleEngine.logDiagnostic(
                    scheduleId,
                    attemptNumber,
                    "MONITOR",
                    "READ_PHONE_STATE missing in CallMonitorService; relying on fallback/CallLog"
                )
                stopCleanly()
            }
            return START_NOT_STICKY
        }

        registerTelephonyListener()
        startOffhookWatchdog(scheduleId, attemptId, attemptNumber)

        return START_NOT_STICKY
    }

    private fun startOffhookWatchdog(scheduleId: Long, attemptId: Long, attemptNumber: Int) {
        offhookWatchdogJob = serviceScope.launch {
            delay(OFFHOOK_TIMEOUT_MILLIS)
            if (!sawOffhook.get() && handlingTerminal.compareAndSet(false, true)) {
                val container = (applicationContext as ADialerApplication).container
                unregisterTelephonyListener()
                SpeakerphoneController.clearSpeakerphone(this@CallMonitorService)
                if (container.scheduleEngine.tryClaimForEvaluation(attemptId)) {
                    container.scheduleEngine.finishEvaluationAndAdvance(
                        attemptId = attemptId,
                        outcome = CallAttemptOutcome.FAILED_TELECOM,
                        endedAtMillis = container.clock.nowMillis(),
                        durationSeconds = null,
                        matchedCallLogId = null,
                        errorDetail = "Call did not enter OFFHOOK within 15s (lockscreen or SIM prompt)"
                    )
                } else {
                    container.scheduleEngine.logDiagnostic(
                        scheduleId,
                        attemptNumber,
                        "MONITOR",
                        "15s OFFHOOK watchdog fired, attempt already evaluated"
                    )
                }
                stopCleanly()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerTelephonyListener() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleCallState(state)
                }
            }
            telephonyCallback = callback
            try {
                tm.registerTelephonyCallback(mainExecutor, callback)
            } catch (_: SecurityException) {
                telephonyCallback = null
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleCallState(state)
                }
            }
            legacyPhoneListener = listener
            try {
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            } catch (_: SecurityException) {
                legacyPhoneListener = null
            }
        }
    }

    private fun unregisterTelephonyListener() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (telephonyCallback as? TelephonyCallback)?.let { cb ->
                runCatching { tm.unregisterTelephonyCallback(cb) }
            }
            telephonyCallback = null
        } else {
            @Suppress("DEPRECATION")
            legacyPhoneListener?.let { listener ->
                runCatching { tm.listen(listener, PhoneStateListener.LISTEN_NONE) }
            }
            legacyPhoneListener = null
        }
    }

    private fun handleCallState(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (sawOffhook.compareAndSet(false, true)) {
                    offhookWatchdogJob?.cancel()
                    if (speakerphoneRequested) {
                        serviceScope.launch {
                            val result = SpeakerphoneController.enableSpeakerphone(this@CallMonitorService)
                            val container = (applicationContext as ADialerApplication).container
                            result.onSuccess { accepted ->
                                if (!accepted) {
                                    container.scheduleEngine.logDiagnostic(
                                        currentScheduleId,
                                        currentAttemptNumber,
                                        "AUDIO",
                                        "Speakerphone routing denied by OEM/non-default-dialer"
                                    )
                                }
                            }.onFailure { err ->
                                container.scheduleEngine.logDiagnostic(
                                    currentScheduleId,
                                    currentAttemptNumber,
                                    "AUDIO",
                                    "Speakerphone routing failed: ${err.javaClass.simpleName}"
                                )
                            }
                        }
                    }
                }
            }

            TelephonyManager.CALL_STATE_IDLE -> {
                if (!sawOffhook.get()) return
                if (!handlingTerminal.compareAndSet(false, true)) return

                offhookWatchdogJob?.cancel()
                unregisterTelephonyListener()
                if (speakerphoneRequested) {
                    SpeakerphoneController.clearSpeakerphone(this)
                }

                val scheduleId = currentScheduleId
                val attemptId = currentAttemptId
                val targetNumber = currentTargetNumber
                val placedAt = currentPlacedAtMillis

                serviceScope.launch {
                    val container = (applicationContext as ADialerApplication).container
                    if (container.scheduleEngine.tryClaimForEvaluation(attemptId)) {
                        val pollResult = container.callLogHelper.pollForAttemptOutcome(
                            targetNumber = targetNumber,
                            placedAtMillis = placedAt
                        )
                        val endedAt = container.clock.nowMillis()
                        when (pollResult) {
                            is CallLogPollResult.Matched -> {
                                val dur = pollResult.entry.durationSeconds
                                val outcome = if (dur > 0L) {
                                    CallAttemptOutcome.ANSWERED_LIKELY
                                } else {
                                    CallAttemptOutcome.UNANSWERED_OR_BUSY
                                }
                                container.scheduleEngine.finishEvaluationAndAdvance(
                                    attemptId = attemptId,
                                    outcome = outcome,
                                    endedAtMillis = endedAt,
                                    durationSeconds = dur,
                                    matchedCallLogId = pollResult.entry.id,
                                    errorDetail = null
                                )
                            }

                            CallLogPollResult.NotFound -> {
                                container.scheduleEngine.finishEvaluationAndAdvance(
                                    attemptId = attemptId,
                                    outcome = CallAttemptOutcome.UNKNOWN_CALL_LOG,
                                    endedAtMillis = endedAt,
                                    durationSeconds = null,
                                    matchedCallLogId = null,
                                    errorDetail = "No matching CallLog entry within polling window"
                                )
                            }

                            CallLogPollResult.PermissionMissing -> {
                                container.scheduleEngine.finishEvaluationAndAdvance(
                                    attemptId = attemptId,
                                    outcome = CallAttemptOutcome.UNKNOWN_CALL_LOG,
                                    endedAtMillis = endedAt,
                                    durationSeconds = null,
                                    matchedCallLogId = null,
                                    errorDetail = "READ_CALL_LOG permission missing"
                                )
                            }
                        }
                    }
                    stopCleanly()
                }
            }
        }
    }

    private fun stopCleanly() {
        activeAttemptId.compareAndSet(currentAttemptId, -1L)
        unregisterTelephonyListener()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        activeAttemptId.compareAndSet(currentAttemptId, -1L)
        offhookWatchdogJob?.cancel()
        unregisterTelephonyListener()
        if (speakerphoneRequested) {
            SpeakerphoneController.clearSpeakerphone(this)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SCHEDULE_ID = "extra_monitor_schedule_id"
        const val EXTRA_ATTEMPT_ID = "extra_monitor_attempt_id"
        const val EXTRA_ATTEMPT_NUMBER = "extra_monitor_attempt_number"
        const val EXTRA_TOTAL_CALLS = "extra_monitor_total_calls"
        const val EXTRA_CONTACT_LABEL = "extra_monitor_contact_label"
        const val EXTRA_TARGET_NUMBER = "extra_monitor_target_number"
        const val EXTRA_PLACED_AT_MILLIS = "extra_monitor_placed_at_millis"
        const val EXTRA_SPEAKERPHONE = "extra_monitor_speakerphone"

        const val OFFHOOK_TIMEOUT_MILLIS = 15_000L

        private val activeAttemptId = AtomicLong(-1L)

        fun isMonitoringAttempt(attemptId: Long): Boolean =
            attemptId > 0L && activeAttemptId.get() == attemptId
    }
}
