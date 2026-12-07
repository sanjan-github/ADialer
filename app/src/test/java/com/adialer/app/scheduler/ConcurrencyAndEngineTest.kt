package com.adialer.app.scheduler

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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ConcurrencyAndEngineTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : Clock {
        override fun nowMillis(): Long = now
        override fun defaultZoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class FakeAlarmGateway(var exactAllowed: Boolean = true) : AlarmGateway {
        data class ArmedAlarm(val scheduleId: Long, val attemptId: Long, val attemptNumber: Int, val triggerAt: Long)

        val armed = mutableMapOf<Long, ArmedAlarm>()
        val cancelCalls = mutableListOf<Long>()

        override fun canScheduleExactAlarms(): Boolean = exactAllowed

        override fun scheduleDispatch(scheduleId: Long, attemptId: Long, attemptNumber: Int, triggerAtMillis: Long): Boolean {
            if (!exactAllowed) return false
            armed[scheduleId] = ArmedAlarm(scheduleId, attemptId, attemptNumber, triggerAtMillis)
            return true
        }

        override fun scheduleSmsDispatch(scheduleId: Long, attemptId: Long, attemptNumber: Int, triggerAtMillis: Long): Boolean {
            if (!exactAllowed) return false
            armed[scheduleId] = ArmedAlarm(scheduleId, attemptId, attemptNumber, triggerAtMillis)
            return true
        }

        override fun scheduleFallbackTimeout(scheduleId: Long, attemptId: Long, attemptNumber: Int, triggerAtMillis: Long) {}

        override fun cancelScheduleAlarms(scheduleId: Long) {
            armed.remove(scheduleId)
            cancelCalls += scheduleId
        }

        override fun cancelDispatchAndWatchdog(scheduleId: Long) {
            armed.remove(scheduleId)
        }
    }

    private class FakeNotificationGateway : ScheduleNotificationGateway {
        val activeCountdowns = mutableSetOf<Long>()
        val attentionAlerts = mutableListOf<Long>()

        override fun showCountdown(schedule: ScheduleEntity, attemptNumber: Int) {
            activeCountdowns += schedule.id
        }

        override fun cancelCountdown(scheduleId: Long) {
            activeCountdowns -= scheduleId
        }

        override fun showWatchdogFsiAlert(schedule: ScheduleEntity, attemptId: Long, attemptNumber: Int) {}
        override fun cancelWatchdogFsiAlert(scheduleId: Long) {}
        override fun showAttentionAlert(scheduleId: Long, title: String, message: String) {
            attentionAlerts += scheduleId
        }
    }

    private class InMemoryDb {
        val mutex = Mutex()
        val schedules = linkedMapOf<Long, ScheduleEntity>()
        val attempts = linkedMapOf<Long, CallAttemptEntity>()
        val logs = mutableListOf<DiagnosticLogEntity>()
        var nextSchId = 1L
        var nextAttId = 1L
        var nextLogId = 1L

        val txRunner = object : TransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T =
                mutex.withLock { block() }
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
            override suspend fun update(schedule: ScheduleEntity) {
                schedules[schedule.id] = schedule
            }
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
            override suspend fun getMatchedCallLogIds(): List<Long> =
                attempts.values.mapNotNull { it.matchedCallLogId }
            override fun observeHistoryRows(includeTests: Boolean, limit: Int): Flow<List<AttemptHistoryRow>> =
                MutableStateFlow(emptyList())
            override suspend fun claimForDialing(attemptId: Long, triggeredAtMillis: Long, placedAtMillis: Long): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.PENDING) return 0
                attempts[attemptId] = cur.copy(
                    outcome = CallAttemptOutcome.DIALING,
                    triggeredAtMillis = cur.triggeredAtMillis ?: triggeredAtMillis,
                    placedAtMillis = placedAtMillis
                )
                return 1
            }
            override suspend fun claimForSending(
                attemptId: Long,
                placedAtMillis: Long,
                partCount: Int,
                initialState: String
            ): Int {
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
            override suspend fun upgradeSmsToDelivered(
                attemptId: Long,
                smsDeliveredState: String,
                smsDeliveredAtMillis: Long
            ): Int {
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
            override suspend fun markPendingTerminal(attemptId: Long, outcome: CallAttemptOutcome, endedAtMillis: Long, errorDetail: String?): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.PENDING) return 0
                attempts[attemptId] = cur.copy(outcome = outcome, endedAtMillis = endedAtMillis, errorDetail = errorDetail)
                return 1
            }
            override suspend fun deferBusyAttempt(attemptId: Long, newScheduledAtMillis: Long, newDeferralCount: Int, errorDetail: String?): Int {
                val cur = attempts[attemptId] ?: return 0
                if (cur.outcome != CallAttemptOutcome.PENDING) return 0
                attempts[attemptId] = cur.copy(scheduledAtMillis = newScheduledAtMillis, busyDeferralCount = newDeferralCount, errorDetail = errorDetail)
                return 1
            }
            override suspend fun cancelPendingForSchedule(scheduleId: Long, endedAtMillis: Long): Int {
                var count = 0
                attempts.keys.toList().forEach { k ->
                    val a = attempts[k]!!
                    if (a.scheduleId == scheduleId && a.outcome == CallAttemptOutcome.PENDING) {
                        attempts[k] = a.copy(outcome = CallAttemptOutcome.CANCELLED_BY_USER, endedAtMillis = endedAtMillis)
                        count++
                    }
                }
                return count
            }
            override suspend fun getOrphanedInFlightAttempts(): List<CallAttemptEntity> =
                attempts.values.filter { a ->
                    val s = schedules[a.scheduleId]
                    s?.status == ScheduleStatus.ACTIVE &&
                        (a.outcome == CallAttemptOutcome.DIALING ||
                            a.outcome == CallAttemptOutcome.SENDING ||
                            a.outcome == CallAttemptOutcome.EVALUATING)
                }
            override suspend fun getOrphanedDialingOrEvaluatingAttempts(): List<CallAttemptEntity> =
                getOrphanedInFlightAttempts()
            override suspend fun hasInFlightAttempt(scheduleId: Long): Boolean =
                attempts.values.any { a ->
                    a.scheduleId == scheduleId &&
                        (a.outcome == CallAttemptOutcome.DIALING ||
                            a.outcome == CallAttemptOutcome.SENDING ||
                            a.outcome == CallAttemptOutcome.EVALUATING)
                }
            override suspend fun getLatestDialingAttempt(): CallAttemptEntity? =
                attempts.values.filter { it.outcome == CallAttemptOutcome.DIALING }.maxByOrNull { it.id }
        }

        val logDao = object : DiagnosticLogDao {
            override fun observeRecent(limit: Int): Flow<List<DiagnosticLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun getRecentSnapshot(limit: Int): List<DiagnosticLogEntity> = logs.takeLast(limit)
            override suspend fun insertRaw(log: DiagnosticLogEntity): Long {
                val id = nextLogId++
                logs += log.copy(id = id)
                return id
            }
            override suspend fun trimToCap() {
                while (logs.size > 500) logs.removeAt(0)
            }
            override suspend fun clearAll() { logs.clear() }
        }
    }

    private fun newEngine(db: InMemoryDb, clock: FakeClock, alarms: FakeAlarmGateway, notifs: FakeNotificationGateway) =
        ScheduleEngine(
            txRunner = db.txRunner,
            scheduleDao = db.scheduleDao,
            attemptDao = db.attemptDao,
            logDao = db.logDao,
            clock = clock,
            alarmGateway = alarms,
            notificationGateway = notifs
        )

    @Test
    fun `3-way race between MonitorService, FallbackReceiver, and Shade Stop never double-advances or arms after CANCELLED`() = runTest {
        val db = InMemoryDb()
        val clock = FakeClock(1_000_000L)
        val alarms = FakeAlarmGateway()
        val notifs = FakeNotificationGateway()
        val engine = newEngine(db, clock, alarms, notifs)

        val created = engine.createSchedule(
            CreateScheduleRequest(
                contactName = "Alice",
                phoneRaw = "+15551234567",
                phoneNormalized = "+15551234567",
                requestedStartAtMillis = 1_010_000L,
                totalCalls = 3,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = true,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 3
            )
        ) as SaveScheduleResult.Created

        val att1 = db.attemptDao.getPendingForSchedule(created.scheduleId)!!
        assertTrue(engine.claimForDialing(created.scheduleId, att1.id))

        // Both MonitorService and FallbackReceiver race to claim DIALING -> EVALUATING simultaneously
        val monitorClaim = async { engine.tryClaimForEvaluation(att1.id) }
        val fallbackClaim = async { engine.tryClaimForEvaluation(att1.id) }
        val wonMonitor = monitorClaim.await()
        val wonFallback = fallbackClaim.await()
        assertTrue(wonMonitor xor wonFallback) // Strictly one wins!

        // Pause before Monitor finishes CallLog poll -> user hits Shade Stop Sequence
        val pollPaused = CompletableDeferred<Unit>()
        val stopApplied = CompletableDeferred<Unit>()
        val monitorFinishJob = async {
            pollPaused.await()
            engine.finishEvaluationAndAdvance(
                attemptId = att1.id,
                outcome = CallAttemptOutcome.UNANSWERED_OR_BUSY,
                endedAtMillis = 1_025_000L,
                durationSeconds = 0L,
                matchedCallLogId = 99L,
                errorDetail = null
            )
        }

        engine.stopSequence(created.scheduleId, "User hit Stop during CallLog poll")
        stopApplied.complete(Unit)
        pollPaused.complete(Unit)
        monitorFinishJob.await()

        val finalSchedule = db.scheduleDao.getById(created.scheduleId)!!
        assertEquals(ScheduleStatus.CANCELLED, finalSchedule.status)
        assertFalse(alarms.armed.containsKey(created.scheduleId))
        assertFalse(notifs.activeCountdowns.contains(created.scheduleId))
        assertEquals(1, db.attempts.size) // Attempt #2 was NEVER created or armed!
    }

    @Test
    fun `boot recovery sweeps orphaned DIALING attempt and arms attempt 2 cleanly`() = runTest {
        val db = InMemoryDb()
        val clock = FakeClock(1_000_000L)
        val alarms = FakeAlarmGateway()
        val notifs = FakeNotificationGateway()
        val engine = newEngine(db, clock, alarms, notifs)

        val created = engine.createSchedule(
            CreateScheduleRequest(
                contactName = "Bob",
                phoneRaw = "+15559876543",
                phoneNormalized = "+15559876543",
                requestedStartAtMillis = 1_010_000L,
                totalCalls = 3,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                simSlotIndex = null,
                subscriptionId = null,
                chimeEnabled = true,
                speakerphoneEnabled = false,
                cancelShieldSeconds = 3
            )
        ) as SaveScheduleResult.Created

        val att1 = db.attemptDao.getPendingForSchedule(created.scheduleId)!!
        clock.now = 1_010_000L
        assertTrue(engine.claimForDialing(created.scheduleId, att1.id))

        // Phone crashes/reboots 30s later while att1 was DIALING
        clock.now = 1_040_000L
        engine.recoverAndRehydrateOnSystemEvent("BOOT_COMPLETED") { _, _ ->
            555L to 0L // CallLog shows unanswered 0s
        }

        val att1After = db.attemptDao.getById(att1.id)!!
        assertEquals(CallAttemptOutcome.UNANSWERED_OR_BUSY, att1After.outcome)
        val schAfter = db.scheduleDao.getById(created.scheduleId)!!
        assertEquals(ScheduleStatus.ACTIVE, schAfter.status)
        assertEquals(1, schAfter.completedCalls)
        assertEquals(2, alarms.armed[created.scheduleId]?.attemptNumber)
    }

    @Test
    fun `diagnostic logs stay capped at 500 rows`() = runTest {
        val db = InMemoryDb()
        val clock = FakeClock()
        val engine = newEngine(db, clock, FakeAlarmGateway(), FakeNotificationGateway())

        repeat(525) { idx ->
            clock.now += 1L
            engine.logDiagnostic(null, null, "TEST", "Row $idx")
        }
        assertEquals(500, db.logs.size)
        assertEquals("Row 524", db.logs.last().message)
    }
}
