package com.adialer.app

import android.app.Application
import android.content.Context
import com.adialer.app.data.ADialerDatabase
import com.adialer.app.data.CallAttemptEntity
import com.adialer.app.domain.CallLogMatcher
import com.adialer.app.domain.Clock
import com.adialer.app.domain.SystemClockUtc
import com.adialer.app.scheduler.AndroidAlarmScheduler
import com.adialer.app.scheduler.CallMonitorGateway
import com.adialer.app.scheduler.NoOpCallMonitorGateway
import com.adialer.app.scheduler.NotificationHelper
import com.adialer.app.scheduler.PreCallCuePlayer
import com.adialer.app.scheduler.ScheduleEngine
import com.adialer.app.telephony.AndroidEmergencyNumberChecker
import com.adialer.app.telephony.AndroidNumberComparator
import com.adialer.app.telephony.CallPlacer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ADialerApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

open class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val clock: Clock = SystemClockUtc
    val database: ADialerDatabase by lazy { ADialerDatabase.build(context) }

    val emergencyNumberChecker by lazy { AndroidEmergencyNumberChecker(context) }
    val numberComparator by lazy { AndroidNumberComparator(context) }
    val callPlacer by lazy { CallPlacer(context) }
    val preCallCuePlayer by lazy { PreCallCuePlayer(context) }
    val alarmScheduler by lazy { AndroidAlarmScheduler(context) }

    open val shadeReceiverClass: Class<*>? = null
    open val callMonitorGateway: CallMonitorGateway = NoOpCallMonitorGateway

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

    open suspend fun lookupAttemptCallLog(
        attempt: CallAttemptEntity,
        scheduleId: Long
    ): Pair<Long?, Long?> = null to null
}
