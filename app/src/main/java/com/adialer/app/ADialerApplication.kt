package com.adialer.app

import android.app.Application
import android.content.Context
import com.adialer.app.data.ADialerDatabase
import com.adialer.app.data.CallAttemptEntity
import com.adialer.app.domain.Clock
import com.adialer.app.domain.SystemClockUtc
import com.adialer.app.scheduler.AndroidAlarmScheduler
import com.adialer.app.scheduler.CallMonitorGateway
import com.adialer.app.scheduler.NotificationHelper
import com.adialer.app.scheduler.PreCallCuePlayer
import com.adialer.app.scheduler.ScheduleEngine
import com.adialer.app.scheduler.ShadeActionReceiver
import com.adialer.app.telephony.AndroidCallMonitorGateway
import com.adialer.app.telephony.AndroidEmergencyNumberChecker
import com.adialer.app.telephony.AndroidNumberComparator
import com.adialer.app.telephony.CallLogHelper
import com.adialer.app.telephony.CallLogPollResult
import com.adialer.app.telephony.CallPlacer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ADialerApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.syncPlatformNightMode(container.settingsRepository.current.themeMode)
    }
}

open class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val clock: Clock = SystemClockUtc
    val database: ADialerDatabase by lazy { ADialerDatabase.build(context) }

    val settingsRepository: com.adialer.app.data.AppSettingsRepository by lazy {
        com.adialer.app.data.AppSettingsRepository(
            prefs = context.getSharedPreferences(
                com.adialer.app.data.AppSettingsRepository.PREFS_NAME,
                Context.MODE_PRIVATE
            ),
            onNightModeChanged = ::syncPlatformNightMode
        )
    }

    fun syncPlatformNightMode(mode: com.adialer.app.data.ThemeMode) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            runCatching {
                val uiModeManager = context.getSystemService(android.app.UiModeManager::class.java)
                val nightMode = when (mode) {
                    com.adialer.app.data.ThemeMode.SYSTEM -> android.app.UiModeManager.MODE_NIGHT_AUTO
                    com.adialer.app.data.ThemeMode.LIGHT -> android.app.UiModeManager.MODE_NIGHT_NO
                    com.adialer.app.data.ThemeMode.DARK -> android.app.UiModeManager.MODE_NIGHT_YES
                }
                uiModeManager?.setApplicationNightMode(nightMode)
            }
        }
    }

    val emergencyNumberChecker by lazy { AndroidEmergencyNumberChecker(context) }
    val numberComparator by lazy { AndroidNumberComparator(context) }
    val callPlacer by lazy { CallPlacer(context) }
    val preCallCuePlayer by lazy { PreCallCuePlayer(context) }
    val alarmScheduler by lazy {
        AndroidAlarmScheduler(
            context = context,
            smsDispatchReceiverClass = com.adialer.app.scheduler.SmsDispatchReceiver::class.java
        )
    }

    val smsSender by lazy {
        com.adialer.app.telephony.AndroidSmsSender(
            context = context,
            emergencyNumberChecker = emergencyNumberChecker,
            receiptReceiverClass = com.adialer.app.telephony.SmsReceiptReceiver::class.java
        )
    }

    open val shadeReceiverClass: Class<*>? = ShadeActionReceiver::class.java
    open val callMonitorGateway: CallMonitorGateway by lazy { AndroidCallMonitorGateway(context) }

    val callLogHelper by lazy {
        CallLogHelper(
            context = context,
            callAttemptDao = database.callAttemptDao(),
            numberComparator = numberComparator
        )
    }

    val notificationHelper by lazy {
        NotificationHelper(
            context = context,
            shadeReceiverClass = shadeReceiverClass
        )
    }

    val scheduleEngine by lazy {
        ScheduleEngine(
            database = database,
            clock = clock,
            alarmGateway = alarmScheduler,
            notificationGateway = notificationHelper
        )
    }

    val smsDispatchCoordinator by lazy {
        com.adialer.app.scheduler.SmsDispatchCoordinator(
            scheduleEngine = scheduleEngine,
            scheduleDao = database.scheduleDao(),
            attemptDao = database.callAttemptDao(),
            smsGateway = smsSender,
            notificationGateway = notificationHelper,
            alarmGateway = alarmScheduler,
            clock = clock,
            notifySmsResult = { schedule, attemptNumber, success, detail ->
                notificationHelper.showSmsResultNotification(schedule, attemptNumber, success, detail)
            }
        )
    }

    open suspend fun lookupAttemptCallLog(
        attempt: CallAttemptEntity,
        scheduleId: Long
    ): Pair<Long?, Long?> {
        val schedule = database.scheduleDao().getById(scheduleId) ?: return null to null
        val placedAt = attempt.placedAtMillis ?: return null to null
        return when (
            val res = callLogHelper.pollForAttemptOutcome(
                targetNumber = schedule.phoneNumberNormalized,
                placedAtMillis = placedAt,
                isOneShot = true
            )
        ) {
            is CallLogPollResult.Matched -> res.entry.id to res.entry.durationSeconds
            CallLogPollResult.NotFound,
            CallLogPollResult.PermissionMissing -> null to null
        }
    }
}
