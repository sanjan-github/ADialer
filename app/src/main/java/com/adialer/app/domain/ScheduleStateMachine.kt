package com.adialer.app.domain

import java.time.ZoneId

data class ScheduleTransition(
    val nextStatus: ScheduleStatus,
    val newCompletedCalls: Int,
    val nextTriggerAtMillis: Long?,
    val nextAttemptNumber: Int?,
    val lastError: String?
)

sealed interface BusyLineDecision {
    data class Defer(val nextTriggerAtMillis: Long, val nextDeferralCount: Int) : BusyLineDecision
    data object Exhausted : BusyLineDecision
}

/**
 * Deterministic state transitions for recurring call attempts across all 11 outcomes.
 */
object ScheduleStateMachine {

    const val MAX_BUSY_DEFERRALS = 5

    fun busyBackoffMillis(nextDeferralCount: Int): Long =
        if (nextDeferralCount <= 2) 30_000L else 60_000L

    fun evaluateBusyLine(currentDeferrals: Int, nowMillis: Long): BusyLineDecision {
        val nextCount = currentDeferrals + 1
        return if (nextCount <= MAX_BUSY_DEFERRALS) {
            BusyLineDecision.Defer(
                nextTriggerAtMillis = nowMillis + busyBackoffMillis(nextCount),
                nextDeferralCount = nextCount
            )
        } else {
            BusyLineDecision.Exhausted
        }
    }

    fun onAttemptTerminal(
        schedule: ScheduleSnapshot,
        attemptNumber: Int,
        outcome: CallAttemptOutcome,
        endedAtMillis: Long,
        fallbackZoneId: ZoneId,
        errorMessage: String? = null
    ): ScheduleTransition? {
        if (schedule.status != ScheduleStatus.ACTIVE) {
            return null
        }
        if (outcome == CallAttemptOutcome.CANCELLED_BY_USER) {
            return ScheduleTransition(
                nextStatus = ScheduleStatus.CANCELLED,
                newCompletedCalls = schedule.completedCalls,
                nextTriggerAtMillis = null,
                nextAttemptNumber = null,
                lastError = null
            )
        }
        if (outcome == CallAttemptOutcome.FAILED_PERMISSION) {
            return ScheduleTransition(
                nextStatus = ScheduleStatus.ATTENTION_NEEDED,
                newCompletedCalls = schedule.completedCalls,
                nextTriggerAtMillis = null,
                nextAttemptNumber = null,
                lastError = errorMessage ?: if (schedule.taskType == ScheduleType.SMS) {
                    "Required SMS or alarm permission missing"
                } else {
                    "Required phone or alarm permission missing"
                }
            )
        }
        val newCompleted = maxOf(schedule.completedCalls, attemptNumber)
        if (schedule.taskType == ScheduleType.CALL &&
            outcome == CallAttemptOutcome.ANSWERED_LIKELY &&
            schedule.stopIfAnswered
        ) {
            return ScheduleTransition(
                nextStatus = ScheduleStatus.COMPLETED_ANSWERED,
                newCompletedCalls = newCompleted,
                nextTriggerAtMillis = null,
                nextAttemptNumber = null,
                lastError = null
            )
        }
        if (!outcome.consumesAttemptSlot) {
            return null
        }
        if (newCompleted >= schedule.totalCalls) {
            return ScheduleTransition(
                nextStatus = ScheduleStatus.COMPLETED_ALL,
                newCompletedCalls = newCompleted,
                nextTriggerAtMillis = null,
                nextAttemptNumber = null,
                lastError = errorMessage
            )
        }
        val zone = IntervalPolicy.safeZoneId(schedule.zoneId, fallbackZoneId)
        val nextTrigger = IntervalPolicy.computeNextTriggerMillis(
            startAtMillis = schedule.startAtMillis,
            intervalMillis = schedule.intervalMillis,
            zoneId = zone,
            previousAttemptNumber = attemptNumber,
            referenceEndedAtMillis = endedAtMillis
        )
        return ScheduleTransition(
            nextStatus = ScheduleStatus.ACTIVE,
            newCompletedCalls = newCompleted,
            nextTriggerAtMillis = nextTrigger,
            nextAttemptNumber = attemptNumber + 1,
            lastError = errorMessage
        )
    }

    fun resolveOrphanedAttemptOutcome(
        placedAtMillis: Long?,
        matchedDurationSeconds: Long?
    ): CallAttemptOutcome = when {
        placedAtMillis == null -> CallAttemptOutcome.FAILED_TELECOM
        matchedDurationSeconds == null -> CallAttemptOutcome.UNKNOWN_CALL_LOG
        matchedDurationSeconds > 0L -> CallAttemptOutcome.ANSWERED_LIKELY
        else -> CallAttemptOutcome.UNANSWERED_OR_BUSY
    }

    fun resolveOrphanedInFlightAttempt(
        taskType: ScheduleType,
        placedAtMillis: Long?,
        smsSentState: String,
        smsDeliveredState: String,
        matchedDurationSeconds: Long?
    ): CallAttemptOutcome {
        if (taskType == ScheduleType.CALL) {
            return resolveOrphanedAttemptOutcome(placedAtMillis, matchedDurationSeconds)
        }
        return when {
            placedAtMillis == null -> CallAttemptOutcome.FAILED_SMS
            smsDeliveredState.isNotEmpty() && smsDeliveredState.all { it == 'D' } ->
                CallAttemptOutcome.SMS_DELIVERED
            smsSentState.isNotEmpty() && smsSentState.all { it == 'S' } ->
                CallAttemptOutcome.SMS_SENT
            else -> CallAttemptOutcome.FAILED_SMS
        }
    }
}
