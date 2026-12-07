package com.adialer.app.scheduler

import android.app.Activity
import android.telephony.SmsManager
import com.adialer.app.data.AttemptHistoryRow
import com.adialer.app.data.CallAttemptDao
import com.adialer.app.data.CallAttemptEntity
import com.adialer.app.data.DiagnosticLogDao
import com.adialer.app.data.DiagnosticLogEntity
import com.adialer.app.data.ScheduleDao
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.data.ScheduleWithAttempts
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.Clock
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.telephony.SmsGateway
import com.adialer.app.telephony.SmsSendDispatchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ScheduleEngineSmsTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : Clock {
        override fun nowMillis(): Long = now
        override fun defaultZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class FakeAlarmGateway : AlarmGateway {
        val armedSms = mutableMapOf<Long, Triple<Long, Int, Long>>()
        val armedCalls = mutableMapOf<Long, Triple<Long, Int, Long>>()
        val fallbackChecks = mutableListOf<Triple<Long, Long, Long>>()
        val cancelled = mutableListOf<Long>()

        override fun canScheduleExactAlarms(): Boolean = true

        override fun scheduleDispatch(
            scheduleId: Long,
            attemptId: Long,
            attemptNumber: Int,
            triggerAtMillis: Long
        ): Boolean {
            armedCalls[scheduleId] = Triple(attemptId, attemptNumber, triggerAtMillis)
            return true
        }

        override fun scheduleSmsDispatch(
            scheduleId: Long,
            attemptId: Long,
            attemptNumber: Int,
            triggerAtMillis: Long
        ): Boolean {
            armedSms[scheduleId] = Triple(attemptId, attemptNumber, triggerAtMillis)
            return true
        }

        override fun scheduleFallbackTimeout(
            scheduleId: Long,
            attemptId: Long,
            attemptNumber: Int,
            triggerAtMillis: Long
        ) {
            fallbackChecks += Triple(scheduleId, attemptId, triggerAtMillis)
        }

        override fun cancelScheduleAlarms(scheduleId: Long) {
            armedSms.remove(scheduleId)
            armedCalls.remove(scheduleId)
            cancelled += scheduleId
        }

        override fun cancelDispatchAndWatchdog(scheduleId: Long) {
            armedSms.remove(scheduleId)
            armedCalls.remove(scheduleId)
        }
    }

    private class FakeNotificationGateway : ScheduleNotificationGateway {
        val countdowns = mutableSetOf<Long>()
        val alerts = mutableListOf<Pair<Long, String>>()
        override fun showCountdown(schedule: ScheduleEntity, attemptNumber: Int) { countdowns += schedule.id }
        override fun cancelCountdown(scheduleId: Long) { countdowns.remove(scheduleId) }
        override fun showWatchdogFsiAlert(schedule: ScheduleEntity, attemptId: Long, attemptNumber: Int) {}
        override fun cancelWatchdogFsiAlert(scheduleId: Long) {}
        override fun showAttentionAlert(scheduleId: Long, title: String, message: String) { alerts += scheduleId to title }
    }

    private class LocalInMemoryStore {
        private var nextSchId = 1L
        private var nextAttId = 100L
        private var nextLogId = 1000L
        private val mutex = Mutex()

        val schedules = linkedMapOf<Long, ScheduleEntity>()
        val attempts = linkedMapOf<Long, CallAttemptEntity>()
        val logs = mutableListOf<DiagnosticLogEntity>()

        val txRunner = object : TransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T = mutex.withLock { block() }
        }

        val scheduleDao = object : ScheduleDao {
            override fun observeAllWithAttempts(includeTests: Boolean): Flow<List<ScheduleWithAttempts>> =
                MutableStateFlow(emptyList())
            override suspend fun getById(scheduleId: Long): ScheduleEntity? = schedules[scheduleId]
            override suspend fun getActiveSchedules(): List<ScheduleEntity> =
                schedules.values.filter { it.status == ScheduleStatus.ACTIVE }
            override suspend fun getNonTerminalTestSchedules(): List<ScheduleEntity> =
                schedules.values.filter { it.isTest && !it.status.isTerminal }
            override suspend fun insert(schedule: ScheduleEntity): Long {
                val id = nextSchId++
                schedules[id] = schedule.copy(id = id)
                return id
            }
            override suspend fun update(schedule: ScheduleEntity) { schedules[schedule.id] = schedule }
            override suspend fun updateAfterAttemptIfActive(
                scheduleId: Long,
                nextTriggerAtMillis: Long?,
                status: ScheduleStatus,
                completedCalls: Int,
                lastError: String?,
                updatedAtMillis: Long
            ): Int {
                val cur = schedules[scheduleId] ?: return 0
                if (cur.status != ScheduleStatus.ACTIVE) return 0
                schedules[scheduleId] = cur.copy(
                    nextTriggerAtMillis = nextTriggerAtMillis,
                    status = status,
                    completedCalls = completedCalls,
                    lastError = lastError,
                    updatedAtMillis = updatedAtMillis
                )
                return 1
            }
            override suspend fun updateStatus(
                scheduleId: Long,
                status: ScheduleStatus,
                nextTriggerAtMillis: Long?,
                lastError: String?,
                updatedAtMillis: Long
            ): Int {
                val cur = schedules[scheduleId] ?: return 0
                schedules[scheduleId] = cur.copy(
                    status = status,
                    nextTriggerAtMillis = nextTriggerAtMillis,
                    lastError = lastError,
                    updatedAtMillis = updatedAtMillis
                )
                return 1
            }
            override suspend fun deleteById(scheduleId: Long) { schedules.remove(scheduleId) }
            override suspend fun clearHistory() {}
        }

        val attemptDao = object : CallAttemptDao {
            override suspend fun insert(attempt: CallAttemptEntity): Long {
                val id = nextAttId++
                attempts[id] = attempt.copy(id = id)
                return id
            }
            override suspend fun getById(attemptId: Long): CallAttemptEntity? = attempts[attemptId]
            override suspend fun getLatestForSchedule(scheduleId: Long): CallAttemptEntity? =
                attempts.values.filter { it.scheduleId == scheduleId }.maxByOrNull { it.id }
            override suspend fun getPendingForSchedule(scheduleId: Long): CallAttemptEntity? =
                attempts.values.filter { it.scheduleId == scheduleId && it.outcome == CallAttemptOutcome.PENDING }.maxByOrNull { it.id }
            override suspend fun getDialingForSchedule(scheduleId: Long): CallAttemptEntity? =
                attempts.values.filter { it.scheduleId == scheduleId && it.outcome == CallAttemptOutcome.DIALING }.maxByOrNull { it.id }
            override suspend fun getMatchedCallLogIds(): List<Long> = emptyList()
            override fun observeHistoryRows(includeTests: Boolean, limit: Int): Flow<List<AttemptHistoryRow>> =
                MutableStateFlow(emptyList())
            override suspend fun claimForDialing(attemptId: Long, triggeredAtMillis: Long, placedAtMillis: Long): Int = 0
            override suspend fun claimForSending(attemptId: Long, placedAtMillis: Long, partCount: Int, initialState: String): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.PENDING) return 0
                attempts[attemptId] = cur.copy(
                    outcome = CallAttemptOutcome.SENDING,
                    placedAtMillis = placedAtMillis,
                    smsPartCount = partCount,
                    smsSentState = initialState,
                    smsDeliveredState = initialState
                )
                return 1
            }
            override suspend fun updateSmsPartStates(
                attemptId: Long,
                smsSentState: String,
                smsDeliveredState: String,
                smsSentAtMillis: Long?,
                smsDeliveredAtMillis: Long?
            ): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.SENDING &&
                    cur.outcome != CallAttemptOutcome.EVALUATING &&
                    cur.outcome != CallAttemptOutcome.SMS_SENT
                ) return 0
                attempts[attemptId] = cur.copy(
                    smsSentState = smsSentState,
                    smsDeliveredState = smsDeliveredState,
                    smsSentAtMillis = smsSentAtMillis,
                    smsDeliveredAtMillis = smsDeliveredAtMillis
                )
                return 1
            }
            override suspend fun upgradeSmsToDelivered(attemptId: Long, smsDeliveredState: String, smsDeliveredAtMillis: Long): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.SMS_SENT) return 0
                attempts[attemptId] = cur.copy(
                    outcome = CallAttemptOutcome.SMS_DELIVERED,
                    smsDeliveredState = smsDeliveredState,
                    smsDeliveredAtMillis = smsDeliveredAtMillis,
                    endedAtMillis = cur.endedAtMillis ?: smsDeliveredAtMillis
                )
                return 1
            }
            override suspend fun claimForEvaluation(attemptId: Long): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.DIALING && cur.outcome != CallAttemptOutcome.SENDING) return 0
                attempts[attemptId] = cur.copy(outcome = CallAttemptOutcome.EVALUATING)
                return 1
            }
            override suspend fun finishEvaluation(
                attemptId: Long,
                outcome: CallAttemptOutcome,
                endedAtMillis: Long,
                durationSeconds: Long?,
                matchedCallLogId: Long?,
                errorDetail: String?
            ): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.EVALUATING) return 0
                attempts[attemptId] = cur.copy(
                    outcome = outcome,
                    endedAtMillis = endedAtMillis,
                    durationSeconds = durationSeconds,
                    matchedCallLogId = matchedCallLogId,
                    errorDetail = errorDetail
                )
                return 1
            }
            override suspend fun deferBusyAttempt(
                attemptId: Long,
                newScheduledAtMillis: Long,
                newDeferralCount: Int,
                errorDetail: String?
            ): Int = 0
            override suspend fun markPendingTerminal(
                attemptId: Long,
                outcome: CallAttemptOutcome,
                endedAtMillis: Long,
                errorDetail: String?
            ): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.PENDING) return 0
                attempts[attemptId] = cur.copy(outcome = outcome, endedAtMillis = endedAtMillis, errorDetail = errorDetail)
                return 1
            }
            override suspend fun cancelPendingForSchedule(scheduleId: Long, endedAtMillis: Long): Int {
                var count = 0
                attempts.replaceAll { _, cur ->
                    if (cur.scheduleId == scheduleId && cur.outcome == CallAttemptOutcome.PENDING) {
                        count++
                        cur.copy(outcome = CallAttemptOutcome.CANCELLED_BY_USER, endedAtMillis = endedAtMillis)
                    } else cur
                }
                return count
            }
            override suspend fun getOrphanedInFlightAttempts(): List<CallAttemptEntity> =
                attempts.values.filter { a ->
                    val s = schedules[a.scheduleId]
                    s?.status == ScheduleStatus.ACTIVE && !a.outcome.isTerminal && a.outcome != CallAttemptOutcome.PENDING
                }
            override suspend fun hasInFlightAttempt(scheduleId: Long): Boolean =
                attempts.values.any { a ->
                    a.scheduleId == scheduleId &&
                        (a.outcome == CallAttemptOutcome.DIALING ||
                            a.outcome == CallAttemptOutcome.SENDING ||
                            a.outcome == CallAttemptOutcome.EVALUATING)
                }
            override suspend fun getLatestDialingAttempt(): CallAttemptEntity? = null
        }

        val logDao = object : DiagnosticLogDao {
            override fun observeRecent(limit: Int): Flow<List<DiagnosticLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun getRecentSnapshot(limit: Int): List<DiagnosticLogEntity> = logs.toList()
            override suspend fun insertRaw(log: DiagnosticLogEntity): Long {
                val id = nextLogId++
                logs += log.copy(id = id)
                return id
            }
            override suspend fun trimToCap() {}
            override suspend fun clearAll() { logs.clear() }
        }
    }

    @Test
    fun `creating blank SMS is rejected and valid SMS arms SMS dispatch only`() = runTest {
        val store = LocalInMemoryStore()
        val clock = FakeClock(1_000_000L)
        val alarms = FakeAlarmGateway()
        val notifs = FakeNotificationGateway()
        val engine = ScheduleEngine(store.txRunner, store.scheduleDao, store.attemptDao, store.logDao, clock, alarms, notifs)

        val err = engine.createSchedule(
            CreateScheduleRequest(
                contactName = "Bob",
                phoneRaw = "+15550001111",
                phoneNormalized = "+15550001111",
                requestedStartAtMillis = 1_060_000L,
                totalCalls = 2,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                simSlotIndex = 0,
                subscriptionId = 1,
                chimeEnabled = true,
                speakerphoneEnabled = true,
                cancelShieldSeconds = 5,
                taskType = ScheduleType.SMS,
                messageBody = "   "
            )
        )
        assertTrue(err is SaveScheduleResult.Error)

        val created = engine.createSchedule(
            CreateScheduleRequest(
                contactName = "Bob",
                phoneRaw = "+15550001111",
                phoneNormalized = "+15550001111",
                requestedStartAtMillis = 1_060_000L,
                totalCalls = 2,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                simSlotIndex = 0,
                subscriptionId = 1,
                chimeEnabled = true,
                speakerphoneEnabled = true,
                cancelShieldSeconds = 5,
                taskType = ScheduleType.SMS,
                messageBody = "Running 5 mins late"
            )
        ) as SaveScheduleResult.Created

        assertTrue(alarms.armedSms.containsKey(created.scheduleId))
        assertFalse(alarms.armedCalls.containsKey(created.scheduleId))
        val saved = store.schedules[created.scheduleId]!!
        assertEquals(ScheduleType.SMS, saved.taskType)
        assertEquals(0, saved.cancelShieldSeconds)
        assertFalse(saved.stopIfAnswered)
    }

    @Test
    fun `multipart SMS receipts advance idempotently and upgrade SENT to DELIVERED without re-incrementing`() = runTest {
        val store = LocalInMemoryStore()
        val clock = FakeClock(1_000_000L)
        val alarms = FakeAlarmGateway()
        val notifs = FakeNotificationGateway()
        val engine = ScheduleEngine(store.txRunner, store.scheduleDao, store.attemptDao, store.logDao, clock, alarms, notifs)

        val gateway = object : SmsGateway {
            override fun sendSms(
                scheduleId: Long,
                attemptId: Long,
                phoneNumber: String,
                messageBody: String,
                subscriptionId: Int?
            ): SmsSendDispatchResult = SmsSendDispatchResult.Dispatched(partCount = 3, subscriptionIdUsed = 1)
        }
        val coordinator = SmsDispatchCoordinator(engine, store.scheduleDao, store.attemptDao, gateway, notifs, alarms, clock)

        val created = engine.createSchedule(
            CreateScheduleRequest(
                contactName = "Mom",
                phoneRaw = "+15551112222",
                phoneNormalized = "+15551112222",
                requestedStartAtMillis = 1_060_000L,
                totalCalls = 2,
                intervalMillis = 120_000L,
                stopIfAnswered = false,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = false,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 0,
                taskType = ScheduleType.SMS,
                messageBody = "Hello multipart ".repeat(25)
            )
        ) as SaveScheduleResult.Created

        val firstAttempt = store.attempts.values.first()
        clock.now = 1_060_000L
        coordinator.dispatchScheduledSms(created.scheduleId, firstAttempt.id)
        assertEquals(CallAttemptOutcome.SENDING, store.attempts[firstAttempt.id]?.outcome)
        assertEquals(1, alarms.fallbackChecks.size)

        // Delivery part 0 arrives early before SENT completes
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 0, isDelivery = true, Activity.RESULT_OK)
        assertEquals(CallAttemptOutcome.SENDING, store.attempts[firstAttempt.id]?.outcome)

        // Parts 0 and 1 SENT arrive
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 0, isDelivery = false, Activity.RESULT_OK)
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 1, isDelivery = false, Activity.RESULT_OK)
        assertEquals(CallAttemptOutcome.SENDING, store.attempts[firstAttempt.id]?.outcome)

        // Part 2 SENT arrives (plus a duplicate replay!) -> advances ONCE to SMS_SENT & arms attempt 2
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 2, isDelivery = false, Activity.RESULT_OK)
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 2, isDelivery = false, Activity.RESULT_OK)

        assertEquals(CallAttemptOutcome.SMS_SENT, store.attempts[firstAttempt.id]?.outcome)
        assertEquals(1, store.schedules[created.scheduleId]?.completedCalls)
        assertEquals(2, store.attempts.size)

        // Remaining delivery parts 1 and 2 arrive -> upgrades attempt 1 atomically without changing completedCalls
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 1, isDelivery = true, Activity.RESULT_OK)
        coordinator.onSmsReceipt(created.scheduleId, firstAttempt.id, 2, isDelivery = true, Activity.RESULT_OK)
        assertEquals(CallAttemptOutcome.SMS_DELIVERED, store.attempts[firstAttempt.id]?.outcome)
        assertEquals(1, store.schedules[created.scheduleId]?.completedCalls)
    }

    @Test
    fun `partial carrier failure, permission missing, timeout, and boot vs time-shift recovery behave safely`() = runTest {
        val store = LocalInMemoryStore()
        val clock = FakeClock(2_000_000L)
        val alarms = FakeAlarmGateway()
        val notifs = FakeNotificationGateway()
        val engine = ScheduleEngine(store.txRunner, store.scheduleDao, store.attemptDao, store.logDao, clock, alarms, notifs)

        var mode = "FAIL_PERM"
        val gateway = object : SmsGateway {
            override fun sendSms(scheduleId: Long, attemptId: Long, phoneNumber: String, messageBody: String, subscriptionId: Int?): SmsSendDispatchResult =
                when (mode) {
                    "FAIL_PERM" -> SmsSendDispatchResult.PermissionMissing("Send SMS missing")
                    else -> SmsSendDispatchResult.Dispatched(partCount = 2, subscriptionIdUsed = null)
                }
        }
        val coordinator = SmsDispatchCoordinator(engine, store.scheduleDao, store.attemptDao, gateway, notifs, alarms, clock)

        val s1 = (engine.createSchedule(
            CreateScheduleRequest(
                contactName = "PermTest",
                phoneRaw = "+15559998888",
                phoneNormalized = "+15559998888",
                requestedStartAtMillis = 2_030_000L,
                totalCalls = 2,
                intervalMillis = 60_000L,
                stopIfAnswered = false,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = false,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 0,
                taskType = ScheduleType.SMS,
                messageBody = "Hi",
                isTest = true
            )
        ) as SaveScheduleResult.Created).scheduleId

        val a1 = store.attempts.values.first { it.scheduleId == s1 }.id
        clock.now = 2_030_000L
        coordinator.dispatchScheduledSms(s1, a1)
        assertEquals(ScheduleStatus.ATTENTION_NEEDED, store.schedules[s1]?.status)
        assertEquals(CallAttemptOutcome.FAILED_PERMISSION, store.attempts[a1]?.outcome)

        // Dispatch OK -> simulate time change (isProcessRestart = false) keeps SENDING intact; boot kills it cleanly
        mode = "OK"
        val s2 = (engine.createSchedule(
            CreateScheduleRequest(
                contactName = "BootTest",
                phoneRaw = "+15557776666",
                phoneNormalized = "+15557776666",
                requestedStartAtMillis = 2_060_000L,
                totalCalls = 1,
                intervalMillis = 60_000L,
                stopIfAnswered = false,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = false,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 0,
                taskType = ScheduleType.SMS,
                messageBody = "Long ".repeat(40),
                isTest = true
            )
        ) as SaveScheduleResult.Created).scheduleId

        val a2 = store.attempts.values.first { it.scheduleId == s2 }.id
        clock.now = 2_060_000L
        coordinator.dispatchScheduledSms(s2, a2)
        assertEquals(CallAttemptOutcome.SENDING, store.attempts[a2]?.outcome)

        engine.recoverAndRehydrateOnSystemEvent("android.intent.action.TIME_SET", isProcessRestart = false) { _, _ -> null to null }
        assertEquals(CallAttemptOutcome.SENDING, store.attempts[a2]?.outcome)

        // Timeout without any carrier ACK fails cleanly with FAILED_SMS
        clock.now = 2_095_000L
        coordinator.onSmsTimeout(s2, a2)
        assertEquals(CallAttemptOutcome.FAILED_SMS, store.attempts[a2]?.outcome)
        assertEquals(ScheduleStatus.COMPLETED_ALL, store.schedules[s2]?.status)

        // Cancel active test schedules ignores already-terminal and cancels active isTest
        val activeTest = (engine.createSchedule(
            CreateScheduleRequest(
                contactName = "ActiveTest",
                phoneRaw = "+15554443333",
                phoneNormalized = "+15554443333",
                requestedStartAtMillis = 2_200_000L,
                totalCalls = 1,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = true,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 3,
                taskType = ScheduleType.CALL,
                isTest = true
            )
        ) as SaveScheduleResult.Created).scheduleId

        engine.cancelActiveTestSchedules()
        assertEquals(ScheduleStatus.CANCELLED, store.schedules[activeTest]?.status)
        assertNotNull(store.schedules[s2]?.status)
        assertEquals(ScheduleStatus.COMPLETED_ALL, store.schedules[s2]?.status)

        // Partial SMS carrier error (part 0 ok, part 1 NO_SERVICE) -> FAILED_SMS
        val s3 = (engine.createSchedule(
            CreateScheduleRequest(
                contactName = "ErrTest",
                phoneRaw = "+15552221111",
                phoneNormalized = "+15552221111",
                requestedStartAtMillis = 2_300_000L,
                totalCalls = 1,
                intervalMillis = 60_000L,
                stopIfAnswered = false,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = false,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 0,
                taskType = ScheduleType.SMS,
                messageBody = "Body ".repeat(40)
            )
        ) as SaveScheduleResult.Created).scheduleId
        val a3 = store.attempts.values.first { it.scheduleId == s3 }.id
        clock.now = 2_300_000L
        coordinator.dispatchScheduledSms(s3, a3)
        coordinator.onSmsReceipt(s3, a3, 0, isDelivery = false, Activity.RESULT_OK)
        coordinator.onSmsReceipt(s3, a3, 1, isDelivery = false, SmsManager.RESULT_ERROR_NO_SERVICE)
        assertEquals(CallAttemptOutcome.FAILED_SMS, store.attempts[a3]?.outcome)
        assertTrue(store.attempts[a3]?.errorDetail?.contains("No cellular signal") == true)
    }
}
