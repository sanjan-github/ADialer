package com.adialer.app.scheduler

import androidx.room.withTransaction
import com.adialer.app.data.ADialerDatabase
import com.adialer.app.data.CallAttemptDao
import com.adialer.app.data.CallAttemptEntity
import com.adialer.app.data.DiagnosticLogDao
import com.adialer.app.data.DiagnosticLogEntity
import com.adialer.app.data.ScheduleDao
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.BusyLineDecision
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.Clock
import com.adialer.app.domain.IntervalPolicy
import com.adialer.app.domain.OutcomeDisplayFormatter
import com.adialer.app.domain.PhoneValidator
import com.adialer.app.domain.RebootAction
import com.adialer.app.domain.ScheduleStateMachine
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.domain.StartTimeValidation
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface TransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

data class CreateScheduleRequest(
    val contactName: String?,
    val phoneRaw: String,
    val phoneNormalized: String,
    val requestedStartAtMillis: Long,
    val totalCalls: Int,
    val intervalMillis: Long,
    val stopIfAnswered: Boolean,
    val simSlotIndex: Int?,
    val subscriptionId: Int?,
    val chimeEnabled: Boolean,
    val speakerphoneEnabled: Boolean,
    val cancelShieldSeconds: Int,
    val taskType: ScheduleType = ScheduleType.CALL,
    val messageBody: String? = null,
    val isTest: Boolean = false
)

sealed interface SaveScheduleResult {
    data class Created(val scheduleId: Long, val needsExactAlarmGrant: Boolean) : SaveScheduleResult
    data object Updated : SaveScheduleResult
    data class Error(val message: String) : SaveScheduleResult
}

/**
 * Coordinates atomic Room transactions, AlarmManager triggers, and persistent countdown notifications.
 */
class ScheduleEngine(
    private val txRunner: TransactionRunner,
    private val scheduleDao: ScheduleDao,
    private val attemptDao: CallAttemptDao,
    private val logDao: DiagnosticLogDao,
    private val clock: Clock,
    private val alarmGateway: AlarmGateway,
    private val notificationGateway: ScheduleNotificationGateway
) {
    constructor(
        database: ADialerDatabase,
        clock: Clock,
        alarmGateway: AlarmGateway,
        notificationGateway: ScheduleNotificationGateway
    ) : this(
        txRunner = object : TransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T =
                database.withTransaction(block)
        },
        scheduleDao = database.scheduleDao(),
        attemptDao = database.callAttemptDao(),
        logDao = database.diagnosticLogDao(),
        clock = clock,
        alarmGateway = alarmGateway,
        notificationGateway = notificationGateway
    )

    private val bootMutex = Mutex()

    suspend fun createSchedule(request: CreateScheduleRequest): SaveScheduleResult {
        val now = clock.nowMillis()
        val startValidation = IntervalPolicy.validateStartTime(request.requestedStartAtMillis, now)
        val triggerAt = when (startValidation) {
            is StartTimeValidation.Valid -> startValidation.triggerAtMillis
            is StartTimeValidation.Invalid -> return SaveScheduleResult.Error(startValidation.reason)
        }
        if (request.totalCalls < 1 || request.intervalMillis <= 0L) {
            return SaveScheduleResult.Error("Count and interval must be positive")
        }
        val cleanBody = request.messageBody?.trim()?.takeIf { it.isNotEmpty() }
        if (request.taskType == ScheduleType.SMS && cleanBody == null) {
            return SaveScheduleResult.Error("Message text cannot be empty")
        }

        val hasExactAlarm = alarmGateway.canScheduleExactAlarms()
        val initialStatus = if (hasExactAlarm) ScheduleStatus.ACTIVE else ScheduleStatus.ATTENTION_NEEDED
        val lastError = if (hasExactAlarm) null else "Grant Exact Alarm permission in Device Readiness"
        val zoneId = clock.defaultZoneId().id
        val isSms = request.taskType == ScheduleType.SMS

        val entity = ScheduleEntity(
            taskType = request.taskType,
            contactName = request.contactName?.trim()?.takeIf { it.isNotEmpty() },
            phoneNumberRaw = request.phoneRaw,
            phoneNumberNormalized = request.phoneNormalized,
            messageBody = if (isSms) cleanBody else null,
            startAtMillis = triggerAt,
            nextTriggerAtMillis = if (hasExactAlarm) triggerAt else null,
            zoneId = zoneId,
            totalCalls = request.totalCalls,
            completedCalls = 0,
            intervalMillis = request.intervalMillis,
            stopIfAnswered = if (isSms) false else request.stopIfAnswered,
            simSlotIndex = request.simSlotIndex,
            subscriptionId = request.subscriptionId,
            chimeEnabled = if (isSms) false else request.chimeEnabled,
            speakerphoneEnabled = if (isSms) false else request.speakerphoneEnabled,
            cancelShieldSeconds = if (isSms) 0 else request.cancelShieldSeconds,
            isTest = request.isTest,
            status = initialStatus,
            lastError = lastError,
            createdAtMillis = now,
            updatedAtMillis = now
        )

        val (scheduleId, attemptId) = txRunner.runInTransaction {
            val id = scheduleDao.insert(entity)
            val attId = attemptDao.insert(
                CallAttemptEntity(
                    scheduleId = id,
                    attemptNumber = 1,
                    scheduledAtMillis = triggerAt,
                    outcome = CallAttemptOutcome.PENDING
                )
            )
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = now,
                    scheduleId = id,
                    attemptNumber = 1,
                    category = if (isSms) "SMS" else "SCHEDULE",
                    message = "Created ${if (isSms) "message" else "call"} schedule (${PhoneValidator.maskPhoneNumber(request.phoneNormalized)}, count=${request.totalCalls})"
                )
            )
            id to attId
        }

        val saved = entity.copy(id = scheduleId)
        if (hasExactAlarm) {
            val armed = armScheduleDispatch(saved, attemptId, 1, triggerAt)
            if (armed) {
                notificationGateway.showCountdown(saved, 1)
                return SaveScheduleResult.Created(scheduleId, needsExactAlarmGrant = false)
            }
            markPermissionNeeded(scheduleId, attemptId, "Exact Alarm permission denied by system")
            return SaveScheduleResult.Created(scheduleId, needsExactAlarmGrant = true)
        } else {
            notificationGateway.showAttentionAlert(
                scheduleId,
                "Exact Alarm Permission Needed",
                "Open Device Readiness to grant Alarms & reminders so scheduled tasks fire on time."
            )
            return SaveScheduleResult.Created(scheduleId, needsExactAlarmGrant = true)
        }
    }

    suspend fun updateSchedule(scheduleId: Long, request: CreateScheduleRequest): SaveScheduleResult {
        val now = clock.nowMillis()
        val existing = scheduleDao.getById(scheduleId)
            ?: return SaveScheduleResult.Error("Schedule no longer exists")
        if (attemptDao.hasInFlightAttempt(scheduleId)) {
            return SaveScheduleResult.Error("Cannot edit while an attempt is currently in progress")
        }
        val latest = attemptDao.getLatestForSchedule(scheduleId)
        if (latest != null && !latest.outcome.isTerminal && latest.outcome != CallAttemptOutcome.PENDING) {
            return SaveScheduleResult.Error("Cannot edit while an attempt is currently in progress")
        }
        val isSms = existing.taskType == ScheduleType.SMS
        val cleanBody = request.messageBody?.trim()?.takeIf { it.isNotEmpty() }
        if (isSms && cleanBody == null) {
            return SaveScheduleResult.Error("Message text cannot be empty")
        }
        val minCount = if (existing.status == ScheduleStatus.ACTIVE) existing.completedCalls + 1 else 1
        if (request.totalCalls < minCount) {
            return SaveScheduleResult.Error("Total attempts must be at least $minCount")
        }
        val startValidation = IntervalPolicy.validateStartTime(request.requestedStartAtMillis, now)
        val triggerAt = when (startValidation) {
            is StartTimeValidation.Valid -> startValidation.triggerAtMillis
            is StartTimeValidation.Invalid -> return SaveScheduleResult.Error(startValidation.reason)
        }

        alarmGateway.cancelScheduleAlarms(scheduleId)
        val hasExactAlarm = alarmGateway.canScheduleExactAlarms()
        val updated = existing.copy(
            contactName = request.contactName?.trim()?.takeIf { it.isNotEmpty() },
            phoneNumberRaw = request.phoneRaw,
            phoneNumberNormalized = request.phoneNormalized,
            messageBody = if (isSms) cleanBody else null,
            startAtMillis = triggerAt,
            nextTriggerAtMillis = if (hasExactAlarm) triggerAt else null,
            totalCalls = request.totalCalls,
            intervalMillis = request.intervalMillis,
            stopIfAnswered = if (isSms) false else request.stopIfAnswered,
            simSlotIndex = request.simSlotIndex,
            subscriptionId = request.subscriptionId,
            chimeEnabled = if (isSms) false else request.chimeEnabled,
            speakerphoneEnabled = if (isSms) false else request.speakerphoneEnabled,
            cancelShieldSeconds = if (isSms) 0 else request.cancelShieldSeconds,
            status = if (hasExactAlarm) ScheduleStatus.ACTIVE else ScheduleStatus.ATTENTION_NEEDED,
            lastError = if (hasExactAlarm) null else "Exact Alarm permission required",
            updatedAtMillis = now
        )

        val nextAttemptNumber = (existing.completedCalls + 1).coerceAtMost(request.totalCalls)
        val attemptId = txRunner.runInTransaction {
            scheduleDao.update(updated)
            val pending = attemptDao.getPendingForSchedule(scheduleId)
            val aid = if (pending != null) {
                attemptDao.markPendingTerminal(pending.id, CallAttemptOutcome.CANCELLED_BY_USER, now, "Edited schedule")
                attemptDao.insert(
                    CallAttemptEntity(
                        scheduleId = scheduleId,
                        attemptNumber = nextAttemptNumber,
                        scheduledAtMillis = triggerAt,
                        outcome = CallAttemptOutcome.PENDING
                    )
                )
            } else {
                attemptDao.insert(
                    CallAttemptEntity(
                        scheduleId = scheduleId,
                        attemptNumber = nextAttemptNumber,
                        scheduledAtMillis = triggerAt,
                        outcome = CallAttemptOutcome.PENDING
                    )
                )
            }
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = now,
                    scheduleId = scheduleId,
                    attemptNumber = nextAttemptNumber,
                    category = "SCHEDULE",
                    message = "Schedule edited; next attempt #$nextAttemptNumber armed"
                )
            )
            aid
        }

        if (hasExactAlarm && armScheduleDispatch(updated, attemptId, nextAttemptNumber, triggerAt)) {
            notificationGateway.showCountdown(updated, nextAttemptNumber)
        } else {
            notificationGateway.cancelCountdown(scheduleId)
        }
        return SaveScheduleResult.Updated
    }

    suspend fun pauseSchedule(scheduleId: Long) {
        val now = clock.nowMillis()
        alarmGateway.cancelScheduleAlarms(scheduleId)
        notificationGateway.cancelCountdown(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)
        txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction
            if (schedule.status == ScheduleStatus.ACTIVE) {
                scheduleDao.updateStatus(scheduleId, ScheduleStatus.PAUSED, schedule.nextTriggerAtMillis, null, now)
                logDao.appendAndTrim(
                    DiagnosticLogEntity(
                        timestampMillis = now,
                        scheduleId = scheduleId,
                        category = "CONTROL",
                        message = "Schedule paused by user"
                    )
                )
            }
        }
    }

    suspend fun resumeSchedule(scheduleId: Long): Boolean {
        val now = clock.nowMillis()
        val schedule = scheduleDao.getById(scheduleId) ?: return false
        if (schedule.status.isTerminal) return false
        if (!alarmGateway.canScheduleExactAlarms()) {
            scheduleDao.updateStatus(
                scheduleId,
                ScheduleStatus.ATTENTION_NEEDED,
                null,
                "Exact Alarm permission missing",
                now
            )
            return false
        }

        val nextAttemptNumber = (schedule.completedCalls + 1).coerceAtMost(schedule.totalCalls)
        val desiredTrigger = schedule.nextTriggerAtMillis?.takeIf { it > now + 1_000L } ?: (now + 2_000L)

        val (updatedSchedule, attemptId) = txRunner.runInTransaction {
            val existingPending = attemptDao.getPendingForSchedule(scheduleId)
            val aid = existingPending?.id ?: attemptDao.insert(
                CallAttemptEntity(
                    scheduleId = scheduleId,
                    attemptNumber = nextAttemptNumber,
                    scheduledAtMillis = desiredTrigger,
                    outcome = CallAttemptOutcome.PENDING
                )
            )
            val nextSch = schedule.copy(
                status = ScheduleStatus.ACTIVE,
                nextTriggerAtMillis = desiredTrigger,
                lastError = null,
                updatedAtMillis = now
            )
            scheduleDao.update(nextSch)
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = now,
                    scheduleId = scheduleId,
                    attemptNumber = nextAttemptNumber,
                    category = "CONTROL",
                    message = "Schedule resumed for attempt #$nextAttemptNumber"
                )
            )
            nextSch to aid
        }

        val armed = armScheduleDispatch(updatedSchedule, attemptId, nextAttemptNumber, desiredTrigger)
        if (armed) {
            notificationGateway.showCountdown(updatedSchedule, nextAttemptNumber)
        } else {
            markPermissionNeeded(scheduleId, attemptId, "Exact Alarm permission revoked during resume")
        }
        return armed
    }

    suspend fun cancelActiveTestSchedules() {
        val activeTests = scheduleDao.getNonTerminalTestSchedules()
        for (schedule in activeTests) {
            stopSequence(schedule.id, "Test schedule stopped (Developer Mode disabled)")
        }
    }

    suspend fun stopSequence(scheduleId: Long, reason: String = "Stopped by user") {
        val now = clock.nowMillis()
        alarmGateway.cancelScheduleAlarms(scheduleId)
        notificationGateway.cancelCountdown(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)
        txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction
            if (!schedule.status.isTerminal) {
                attemptDao.cancelPendingForSchedule(scheduleId, now)
                scheduleDao.updateStatus(scheduleId, ScheduleStatus.CANCELLED, null, null, now)
                logDao.appendAndTrim(
                    DiagnosticLogEntity(
                        timestampMillis = now,
                        scheduleId = scheduleId,
                        category = "CONTROL",
                        message = reason
                    )
                )
            }
        }
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        val schedule = scheduleDao.getById(scheduleId) ?: return
        if (schedule.status.isTerminal) {
            alarmGateway.cancelScheduleAlarms(scheduleId)
            notificationGateway.cancelCountdown(scheduleId)
            scheduleDao.deleteById(scheduleId)
        } else {
            stopSequence(scheduleId, "Schedule stopped and archived")
        }
    }

    suspend fun clearHistory() {
        scheduleDao.clearHistory()
    }

    suspend fun skipAttempt(scheduleId: Long, attemptId: Long? = null) {
        val now = clock.nowMillis()
        alarmGateway.cancelScheduleAlarms(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)

        var nextScheduleToArm: ScheduleEntity? = null
        var nextAttemptIdToArm: Long? = null
        var nextAttemptNumberToArm: Int? = null

        txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction
            if (schedule.status != ScheduleStatus.ACTIVE) return@runInTransaction

            val pending = if (attemptId != null && attemptId > 0L) {
                attemptDao.getById(attemptId)
            } else {
                attemptDao.getPendingForSchedule(scheduleId)
            } ?: return@runInTransaction

            val marked = attemptDao.markPendingTerminal(
                attemptId = pending.id,
                outcome = CallAttemptOutcome.SKIPPED,
                endedAtMillis = now,
                errorDetail = "Skipped by user"
            )
            if (marked != 1) return@runInTransaction

            val transition = ScheduleStateMachine.onAttemptTerminal(
                schedule = schedule.toSnapshot(),
                attemptNumber = pending.attemptNumber,
                outcome = CallAttemptOutcome.SKIPPED,
                endedAtMillis = now,
                fallbackZoneId = clock.defaultZoneId(),
                errorMessage = null
            ) ?: return@runInTransaction

            val updatedCount = scheduleDao.updateAfterAttemptIfActive(
                scheduleId = scheduleId,
                nextTriggerAtMillis = transition.nextTriggerAtMillis,
                status = transition.nextStatus,
                completedCalls = transition.newCompletedCalls,
                lastError = transition.lastError,
                updatedAtMillis = now
            )
            if (updatedCount != 1) return@runInTransaction

            val statusLabel = OutcomeDisplayFormatter.formatScheduleStatusLabel(transition.nextStatus, schedule.taskType)
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = now,
                    scheduleId = scheduleId,
                    attemptNumber = pending.attemptNumber,
                    category = "CONTROL",
                    message = "Attempt #${pending.attemptNumber} skipped -> $statusLabel"
                )
            )

            val nextNum = transition.nextAttemptNumber
            val nextAt = transition.nextTriggerAtMillis
            if (transition.nextStatus == ScheduleStatus.ACTIVE && nextNum != null && nextAt != null) {
                val createdId = attemptDao.insert(
                    CallAttemptEntity(
                        scheduleId = scheduleId,
                        attemptNumber = nextNum,
                        scheduledAtMillis = nextAt,
                        outcome = CallAttemptOutcome.PENDING
                    )
                )
                nextScheduleToArm = schedule.copy(
                    status = ScheduleStatus.ACTIVE,
                    completedCalls = transition.newCompletedCalls,
                    nextTriggerAtMillis = nextAt
                )
                nextAttemptIdToArm = createdId
                nextAttemptNumberToArm = nextNum
            }
        }

        val sch = nextScheduleToArm
        val attId = nextAttemptIdToArm
        val attNum = nextAttemptNumberToArm
        if (sch != null && attId != null && attNum != null && sch.nextTriggerAtMillis != null) {
            if (armScheduleDispatch(sch, attId, attNum, sch.nextTriggerAtMillis)) {
                notificationGateway.showCountdown(sch, attNum)
            } else {
                markPermissionNeeded(sch.id, attId, "Exact Alarm permission revoked")
            }
        } else {
            notificationGateway.cancelCountdown(scheduleId)
        }
    }

    suspend fun deferBusyOrCollidingAttempt(
        scheduleId: Long,
        attemptId: Long,
        reason: String
    ): BusyLineDecision? {
        val now = clock.nowMillis()
        alarmGateway.cancelScheduleAlarms(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)

        var deferredSchedule: ScheduleEntity? = null
        var deferredAttemptNumber: Int? = null
        var decisionResult: BusyLineDecision? = null

        var nextScheduleToArm: ScheduleEntity? = null
        var nextAttemptIdToArm: Long? = null
        var nextAttemptNumberToArm: Int? = null

        txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction
            if (schedule.status != ScheduleStatus.ACTIVE) return@runInTransaction
            val attempt = attemptDao.getById(attemptId) ?: return@runInTransaction
            if (attempt.outcome != CallAttemptOutcome.PENDING) return@runInTransaction

            val decision = ScheduleStateMachine.evaluateBusyLine(attempt.busyDeferralCount, now)
            decisionResult = decision

            when (decision) {
                is BusyLineDecision.Defer -> {
                    attemptDao.deferBusyAttempt(
                        attemptId = attempt.id,
                        newScheduledAtMillis = decision.nextTriggerAtMillis,
                        newDeferralCount = decision.nextDeferralCount,
                        errorDetail = reason
                    )
                    scheduleDao.updateAfterAttemptIfActive(
                        scheduleId = scheduleId,
                        nextTriggerAtMillis = decision.nextTriggerAtMillis,
                        status = ScheduleStatus.ACTIVE,
                        completedCalls = schedule.completedCalls,
                        lastError = reason,
                        updatedAtMillis = now
                    )
                    logDao.appendAndTrim(
                        DiagnosticLogEntity(
                            timestampMillis = now,
                            scheduleId = scheduleId,
                            attemptNumber = attempt.attemptNumber,
                            category = "DEFER",
                            message = "$reason (deferral ${decision.nextDeferralCount}/${ScheduleStateMachine.MAX_BUSY_DEFERRALS})"
                        )
                    )
                    deferredSchedule = schedule.copy(nextTriggerAtMillis = decision.nextTriggerAtMillis)
                    deferredAttemptNumber = attempt.attemptNumber
                }

                BusyLineDecision.Exhausted -> {
                    attemptDao.markPendingTerminal(
                        attemptId = attempt.id,
                        outcome = CallAttemptOutcome.FAILED_BUSY_LINE,
                        endedAtMillis = now,
                        errorDetail = "Line remained busy after ${ScheduleStateMachine.MAX_BUSY_DEFERRALS} deferrals"
                    )
                    val transition = ScheduleStateMachine.onAttemptTerminal(
                        schedule = schedule.toSnapshot(),
                        attemptNumber = attempt.attemptNumber,
                        outcome = CallAttemptOutcome.FAILED_BUSY_LINE,
                        endedAtMillis = now,
                        fallbackZoneId = clock.defaultZoneId(),
                        errorMessage = "Line busy (max deferrals reached)"
                    ) ?: return@runInTransaction

                    scheduleDao.updateAfterAttemptIfActive(
                        scheduleId = scheduleId,
                        nextTriggerAtMillis = transition.nextTriggerAtMillis,
                        status = transition.nextStatus,
                        completedCalls = transition.newCompletedCalls,
                        lastError = transition.lastError,
                        updatedAtMillis = now
                    )
                    logDao.appendAndTrim(
                        DiagnosticLogEntity(
                            timestampMillis = now,
                            scheduleId = scheduleId,
                            attemptNumber = attempt.attemptNumber,
                            category = "DEFER",
                            message = "Max busy deferrals exhausted -> status=${transition.nextStatus}"
                        )
                    )
                    val nextNum = transition.nextAttemptNumber
                    val nextAt = transition.nextTriggerAtMillis
                    if (transition.nextStatus == ScheduleStatus.ACTIVE && nextNum != null && nextAt != null) {
                        val createdId = attemptDao.insert(
                            CallAttemptEntity(
                                scheduleId = scheduleId,
                                attemptNumber = nextNum,
                                scheduledAtMillis = nextAt,
                                outcome = CallAttemptOutcome.PENDING
                            )
                        )
                        nextScheduleToArm = schedule.copy(
                            status = ScheduleStatus.ACTIVE,
                            completedCalls = transition.newCompletedCalls,
                            nextTriggerAtMillis = nextAt
                        )
                        nextAttemptIdToArm = createdId
                        nextAttemptNumberToArm = nextNum
                    }
                }
            }
        }

        val defSch = deferredSchedule
        val defNum = deferredAttemptNumber
        if (defSch != null && defNum != null && defSch.nextTriggerAtMillis != null) {
            if (armScheduleDispatch(defSch, attemptId, defNum, defSch.nextTriggerAtMillis)) {
                notificationGateway.showCountdown(defSch, defNum)
            } else {
                markPermissionNeeded(defSch.id, attemptId, "Exact Alarm permission missing during busy deferral")
            }
        }

        val nextSch = nextScheduleToArm
        val nextId = nextAttemptIdToArm
        val nextNum = nextAttemptNumberToArm
        if (nextSch != null && nextId != null && nextNum != null && nextSch.nextTriggerAtMillis != null) {
            if (armScheduleDispatch(nextSch, nextId, nextNum, nextSch.nextTriggerAtMillis)) {
                notificationGateway.showCountdown(nextSch, nextNum)
            } else {
                markPermissionNeeded(nextSch.id, nextId, "Exact Alarm permission missing")
            }
        } else if (deferredSchedule == null) {
            notificationGateway.cancelCountdown(scheduleId)
        }

        return decisionResult
    }

    suspend fun claimForDialing(scheduleId: Long, attemptId: Long): Boolean {
        val now = clock.nowMillis()
        alarmGateway.cancelDispatchAndWatchdog(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)
        return txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction false
            if (schedule.status != ScheduleStatus.ACTIVE) return@runInTransaction false
            val updated = attemptDao.claimForDialing(
                attemptId = attemptId,
                triggeredAtMillis = now,
                placedAtMillis = now
            )
            if (updated == 1) {
                logDao.appendAndTrim(
                    DiagnosticLogEntity(
                        timestampMillis = now,
                        scheduleId = scheduleId,
                        category = "DIAL",
                        message = "Attempt #$attemptId claimed for dialing"
                    )
                )
                true
            } else {
                false
            }
        }
    }

    suspend fun markPermissionNeeded(scheduleId: Long, attemptId: Long?, errorMessage: String) {
        val now = clock.nowMillis()
        alarmGateway.cancelScheduleAlarms(scheduleId)
        notificationGateway.cancelCountdown(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)
        txRunner.runInTransaction {
            if (attemptId != null) {
                attemptDao.markPendingTerminal(
                    attemptId = attemptId,
                    outcome = CallAttemptOutcome.FAILED_PERMISSION,
                    endedAtMillis = now,
                    errorDetail = errorMessage
                )
            }
            scheduleDao.updateStatus(scheduleId, ScheduleStatus.ATTENTION_NEEDED, null, errorMessage, now)
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = now,
                    scheduleId = scheduleId,
                    category = "PERMISSION",
                    message = errorMessage
                )
            )
        }
        notificationGateway.showAttentionAlert(scheduleId, "Schedule Paused: Permission Needed", errorMessage)
    }

    suspend fun claimForSending(scheduleId: Long, attemptId: Long, partCount: Int): Boolean {
        val now = clock.nowMillis()
        alarmGateway.cancelDispatchAndWatchdog(scheduleId)
        notificationGateway.cancelWatchdogFsiAlert(scheduleId)
        val safeParts = partCount.coerceAtLeast(1)
        val initialState = "P".repeat(safeParts)
        return txRunner.runInTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@runInTransaction false
            if (schedule.status != ScheduleStatus.ACTIVE || schedule.taskType != ScheduleType.SMS) {
                return@runInTransaction false
            }
            val updated = attemptDao.claimForSending(
                attemptId = attemptId,
                placedAtMillis = now,
                partCount = safeParts,
                initialState = initialState
            )
            if (updated == 1) {
                logDao.appendAndTrim(
                    DiagnosticLogEntity(
                        timestampMillis = now,
                        scheduleId = scheduleId,
                        category = "SMS",
                        message = "Message attempt #$attemptId claimed for sending ($safeParts parts)"
                    )
                )
                true
            } else {
                false
            }
        }
    }

    suspend fun failInFlightAttemptImmediately(
        scheduleId: Long,
        attemptId: Long,
        outcome: CallAttemptOutcome,
        errorDetail: String
    ) {
        val now = clock.nowMillis()
        val claimed = attemptDao.claimForEvaluation(attemptId)
        if (claimed == 1) {
            finishEvaluationAndAdvance(
                attemptId = attemptId,
                outcome = outcome,
                endedAtMillis = now,
                durationSeconds = null,
                matchedCallLogId = null,
                errorDetail = errorDetail
            )
        }
    }

    suspend fun failDialingAttemptImmediately(
        scheduleId: Long,
        attemptId: Long,
        outcome: CallAttemptOutcome,
        errorDetail: String
    ) = failInFlightAttemptImmediately(scheduleId, attemptId, outcome, errorDetail)

    suspend fun tryClaimForEvaluation(attemptId: Long): Boolean =
        attemptDao.claimForEvaluation(attemptId) == 1

    suspend fun finishEvaluationAndAdvance(
        attemptId: Long,
        outcome: CallAttemptOutcome,
        endedAtMillis: Long,
        durationSeconds: Long?,
        matchedCallLogId: Long?,
        errorDetail: String?
    ) {
        var nextScheduleToArm: ScheduleEntity? = null
        var nextAttemptIdToArm: Long? = null
        var nextAttemptNumberToArm: Int? = null
        var resolvedScheduleId = 0L

        txRunner.runInTransaction {
            val attempt = attemptDao.getById(attemptId) ?: return@runInTransaction
            resolvedScheduleId = attempt.scheduleId
            val updatedEval = attemptDao.finishEvaluation(
                attemptId = attemptId,
                outcome = outcome,
                endedAtMillis = endedAtMillis,
                durationSeconds = durationSeconds,
                matchedCallLogId = matchedCallLogId,
                errorDetail = errorDetail
            )
            if (updatedEval != 1) return@runInTransaction

            val schedule = scheduleDao.getById(attempt.scheduleId) ?: return@runInTransaction
            val transition = ScheduleStateMachine.onAttemptTerminal(
                schedule = schedule.toSnapshot(),
                attemptNumber = attempt.attemptNumber,
                outcome = outcome,
                endedAtMillis = endedAtMillis,
                fallbackZoneId = clock.defaultZoneId(),
                errorMessage = errorDetail
            ) ?: return@runInTransaction

            val rowUpdated = scheduleDao.updateAfterAttemptIfActive(
                scheduleId = schedule.id,
                nextTriggerAtMillis = transition.nextTriggerAtMillis,
                status = transition.nextStatus,
                completedCalls = transition.newCompletedCalls,
                lastError = transition.lastError,
                updatedAtMillis = endedAtMillis
            )
            if (rowUpdated != 1) return@runInTransaction

            val durSuffix = durationSeconds?.let { " (${it}s)" } ?: ""
            val outcomeLabel = OutcomeDisplayFormatter.formatOutcomeLabel(outcome, schedule.taskType)
            val statusLabel = OutcomeDisplayFormatter.formatScheduleStatusLabel(transition.nextStatus, schedule.taskType)
            logDao.appendAndTrim(
                DiagnosticLogEntity(
                    timestampMillis = endedAtMillis,
                    scheduleId = schedule.id,
                    attemptNumber = attempt.attemptNumber,
                    category = if (schedule.taskType == ScheduleType.SMS) "SMS" else "EVAL",
                    message = "Attempt #${attempt.attemptNumber}: $outcomeLabel$durSuffix -> $statusLabel"
                )
            )

            val nextNum = transition.nextAttemptNumber
            val nextAt = transition.nextTriggerAtMillis
            if (transition.nextStatus == ScheduleStatus.ACTIVE && nextNum != null && nextAt != null) {
                val createdId = attemptDao.insert(
                    CallAttemptEntity(
                        scheduleId = schedule.id,
                        attemptNumber = nextNum,
                        scheduledAtMillis = nextAt,
                        outcome = CallAttemptOutcome.PENDING
                    )
                )
                nextScheduleToArm = schedule.copy(
                    status = ScheduleStatus.ACTIVE,
                    completedCalls = transition.newCompletedCalls,
                    nextTriggerAtMillis = nextAt,
                    lastError = transition.lastError
                )
                nextAttemptIdToArm = createdId
                nextAttemptNumberToArm = nextNum
            }
        }

        if (resolvedScheduleId == 0L) return

        val nextSch = nextScheduleToArm
        val nextId = nextAttemptIdToArm
        val nextNum = nextAttemptNumberToArm
        if (nextSch != null && nextId != null && nextNum != null && nextSch.nextTriggerAtMillis != null) {
            if (armScheduleDispatch(nextSch, nextId, nextNum, nextSch.nextTriggerAtMillis)) {
                notificationGateway.showCountdown(nextSch, nextNum)
            } else {
                markPermissionNeeded(nextSch.id, nextId, "Exact Alarm permission missing for next attempt")
            }
        } else {
            notificationGateway.cancelCountdown(resolvedScheduleId)
            alarmGateway.cancelScheduleAlarms(resolvedScheduleId)
        }
    }

    suspend fun recoverAndRehydrateOnSystemEvent(
        eventName: String,
        isProcessRestart: Boolean = true,
        callLogMatchLookup: suspend (CallAttemptEntity, ScheduleEntity) -> Pair<Long?, Long?>
    ) {
        bootMutex.withLock {
            val now = clock.nowMillis()
            val cleanEvent = OutcomeDisplayFormatter.sanitizeDiagnosticText(eventName)
            logDiagnostic(null, null, "BOOT", "Re-hydrating active schedules ($cleanEvent)")

            // 1. Sweep orphaned DIALING / SENDING / EVALUATING attempts safely
            val orphans = attemptDao.getOrphanedInFlightAttempts()
            for (orphan in orphans) {
                if (orphan.outcome == CallAttemptOutcome.SENDING && !isProcessRestart) {
                    // Process stayed alive across time/permission event; preserve active SMS receipt window
                    continue
                }
                val schedule = scheduleDao.getById(orphan.scheduleId) ?: continue
                if (orphan.outcome == CallAttemptOutcome.DIALING || orphan.outcome == CallAttemptOutcome.SENDING) {
                    attemptDao.claimForEvaluation(orphan.id)
                }
                val (matchedId, matchedDuration) = if (
                    schedule.taskType == ScheduleType.CALL && orphan.placedAtMillis != null
                ) {
                    callLogMatchLookup(orphan, schedule)
                } else {
                    null to null
                }
                val resolvedOutcome = ScheduleStateMachine.resolveOrphanedInFlightAttempt(
                    taskType = schedule.taskType,
                    placedAtMillis = orphan.placedAtMillis,
                    smsSentState = orphan.smsSentState,
                    smsDeliveredState = orphan.smsDeliveredState,
                    matchedDurationSeconds = matchedDuration
                )
                finishEvaluationAndAdvance(
                    attemptId = orphan.id,
                    outcome = resolvedOutcome,
                    endedAtMillis = now,
                    durationSeconds = matchedDuration,
                    matchedCallLogId = matchedId,
                    errorDetail = "Recovered interrupted attempt after $cleanEvent"
                )
            }

            // 2. Re-arm all ACTIVE schedules with staggered overdue recovery
            val activeSchedules = scheduleDao.getActiveSchedules()
            var staggerIndex = 0
            for (schedule in activeSchedules) {
                val pending = attemptDao.getPendingForSchedule(schedule.id)
                val targetAttemptNumber = pending?.attemptNumber
                    ?: (schedule.completedCalls + 1).coerceAtMost(schedule.totalCalls)
                val currentTrigger = schedule.nextTriggerAtMillis ?: schedule.startAtMillis
                val zone = IntervalPolicy.safeZoneId(schedule.zoneId, clock.defaultZoneId())

                when (
                    val action = IntervalPolicy.computeRebootDecision(
                        nextTriggerAtMillis = currentTrigger,
                        startAtMillis = schedule.startAtMillis,
                        intervalMillis = schedule.intervalMillis,
                        zoneId = zone,
                        completedCalls = schedule.completedCalls,
                        nowMillis = now,
                        staggerIndex = staggerIndex
                    )
                ) {
                    is RebootAction.ArmAt -> {
                        if (currentTrigger <= now) staggerIndex++
                        val attemptId = pending?.id ?: attemptDao.insert(
                            CallAttemptEntity(
                                scheduleId = schedule.id,
                                attemptNumber = targetAttemptNumber,
                                scheduledAtMillis = action.triggerAtMillis,
                                outcome = CallAttemptOutcome.PENDING
                            )
                        )
                        val updatedSch = schedule.copy(
                            nextTriggerAtMillis = action.triggerAtMillis,
                            updatedAtMillis = now
                        )
                        scheduleDao.update(updatedSch)
                        if (armScheduleDispatch(updatedSch, attemptId, targetAttemptNumber, action.triggerAtMillis)) {
                            notificationGateway.showCountdown(updatedSch, targetAttemptNumber)
                        } else {
                            markPermissionNeeded(schedule.id, attemptId, "Exact Alarm permission needed after $cleanEvent")
                        }
                    }

                    is RebootAction.MarkMissedAttention -> {
                        markPermissionNeeded(schedule.id, pending?.id, action.reason)
                    }
                }
            }
        }
    }

    private fun armScheduleDispatch(
        schedule: ScheduleEntity,
        attemptId: Long,
        attemptNumber: Int,
        triggerAtMillis: Long
    ): Boolean = if (schedule.taskType == ScheduleType.SMS) {
        alarmGateway.scheduleSmsDispatch(schedule.id, attemptId, attemptNumber, triggerAtMillis)
    } else {
        alarmGateway.scheduleDispatch(schedule.id, attemptId, attemptNumber, triggerAtMillis)
    }

    suspend fun logDiagnostic(
        scheduleId: Long?,
        attemptNumber: Int?,
        category: String,
        message: String
    ) {
        logDao.appendAndTrim(
            DiagnosticLogEntity(
                timestampMillis = clock.nowMillis(),
                scheduleId = scheduleId,
                attemptNumber = attemptNumber,
                category = category,
                message = message
            )
        )
    }
}
