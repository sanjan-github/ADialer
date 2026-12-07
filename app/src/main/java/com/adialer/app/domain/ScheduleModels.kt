package com.adialer.app.domain

enum class ScheduleType {
    CALL,
    SMS
}

enum class ScheduleStatus {
    ACTIVE,
    PAUSED,
    ATTENTION_NEEDED,
    COMPLETED_ALL,
    COMPLETED_ANSWERED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED_ALL || this == COMPLETED_ANSWERED || this == CANCELLED
}

enum class CallAttemptOutcome {
    PENDING,
    DIALING,
    SENDING,
    EVALUATING,
    ANSWERED_LIKELY,
    UNANSWERED_OR_BUSY,
    UNKNOWN_CALL_LOG,
    SMS_SENT,
    SMS_DELIVERED,
    SKIPPED,
    CANCELLED_BY_USER,
    FAILED_BUSY_LINE,
    FAILED_TELECOM,
    FAILED_SMS,
    FAILED_PERMISSION;

    val isTerminal: Boolean
        get() = this != PENDING &&
            this != DIALING &&
            this != SENDING &&
            this != EVALUATING

    val consumesAttemptSlot: Boolean
        get() = when (this) {
            ANSWERED_LIKELY,
            UNANSWERED_OR_BUSY,
            UNKNOWN_CALL_LOG,
            SMS_SENT,
            SMS_DELIVERED,
            SKIPPED,
            FAILED_TELECOM,
            FAILED_SMS,
            FAILED_BUSY_LINE -> true
            PENDING,
            DIALING,
            SENDING,
            EVALUATING,
            CANCELLED_BY_USER,
            FAILED_PERMISSION -> false
        }
}

enum class IntervalUnit(val shortLabel: String, val displayName: String, val unitMillis: Long) {
    SECONDS("s", "Seconds", 1_000L),
    MINUTES("m", "Minutes", 60_000L),
    HOURS("h", "Hours", 3_600_000L),
    DAYS("d", "Days", 86_400_000L)
}

data class ScheduleSnapshot(
    val id: Long,
    val startAtMillis: Long,
    val nextTriggerAtMillis: Long?,
    val zoneId: String,
    val totalCalls: Int,
    val completedCalls: Int,
    val intervalMillis: Long,
    val stopIfAnswered: Boolean,
    val status: ScheduleStatus,
    val taskType: ScheduleType = ScheduleType.CALL
)

data class CallAttemptSnapshot(
    val id: Long,
    val scheduleId: Long,
    val attemptNumber: Int,
    val scheduledAtMillis: Long,
    val placedAtMillis: Long?,
    val busyDeferralCount: Int,
    val outcome: CallAttemptOutcome
)
