package com.adialer.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface StartTimeValidation {
    data class Valid(val triggerAtMillis: Long) : StartTimeValidation
    data class Invalid(val reason: String) : StartTimeValidation
}

sealed interface RebootAction {
    data class ArmAt(val triggerAtMillis: Long) : RebootAction
    data class MarkMissedAttention(val reason: String) : RebootAction
}

/**
 * Pure time-and-cadence math for ADialer schedules:
 * - Intervals < 15 min use cooldown from call end (`callEndedAt + intervalMillis`) to prevent call collision.
 * - Intervals >= 15 min step along a DST-aware ZonedDateTime grid anchored at `startAtMillis`.
 */
object IntervalPolicy {

    const val SHORT_COOLDOWN_THRESHOLD_MILLIS: Long = 15L * 60L * 1_000L
    const val MINUTE_BOUNDARY_GRACE_MILLIS: Long = 59_999L
    const val SAME_MINUTE_CLAMP_OFFSET_MILLIS: Long = 2_000L
    const val LONG_GRID_CLEARANCE_MILLIS: Long = 10_000L
    const val REBOOT_GRACE_WINDOW_MILLIS: Long = 10L * 60L * 1_000L
    const val REBOOT_STAGGER_BASE_MILLIS: Long = 10_000L
    const val REBOOT_STAGGER_STEP_MILLIS: Long = 15_000L
    private const val DAY_MILLIS: Long = 86_400_000L

    fun validateStartTime(selectedAtMillis: Long, nowMillis: Long): StartTimeValidation {
        if (selectedAtMillis < nowMillis - MINUTE_BOUNDARY_GRACE_MILLIS) {
            return StartTimeValidation.Invalid("Start time must be in the future")
        }
        val clamped = maxOf(selectedAtMillis, nowMillis + SAME_MINUTE_CLAMP_OFFSET_MILLIS)
        return StartTimeValidation.Valid(clamped)
    }

    fun computeNextTriggerMillis(
        startAtMillis: Long,
        intervalMillis: Long,
        zoneId: ZoneId,
        previousAttemptNumber: Int,
        referenceEndedAtMillis: Long
    ): Long {
        require(intervalMillis > 0L) { "intervalMillis must be positive" }
        require(previousAttemptNumber >= 1) { "previousAttemptNumber must be >= 1" }

        if (intervalMillis < SHORT_COOLDOWN_THRESHOLD_MILLIS) {
            return referenceEndedAtMillis + intervalMillis
        }

        val minNextMillis = referenceEndedAtMillis + LONG_GRID_CLEARANCE_MILLIS
        val anchorZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(startAtMillis), zoneId)
        var step = previousAttemptNumber.toLong()

        while (true) {
            val candidateMillis = stepGridZoned(anchorZdt, intervalMillis, step).toInstant().toEpochMilli()
            if (candidateMillis >= minNextMillis) {
                return candidateMillis
            }
            step++
        }
    }

    fun computeRebootDecision(
        nextTriggerAtMillis: Long,
        startAtMillis: Long,
        intervalMillis: Long,
        zoneId: ZoneId,
        completedCalls: Int,
        nowMillis: Long,
        staggerIndex: Int
    ): RebootAction {
        if (nextTriggerAtMillis > nowMillis) {
            return RebootAction.ArmAt(nextTriggerAtMillis)
        }
        val overdueMillis = nowMillis - nextTriggerAtMillis
        if (overdueMillis <= REBOOT_GRACE_WINDOW_MILLIS) {
            val staggered = nowMillis + REBOOT_STAGGER_BASE_MILLIS + (staggerIndex * REBOOT_STAGGER_STEP_MILLIS)
            return RebootAction.ArmAt(staggered)
        }
        if (intervalMillis >= SHORT_COOLDOWN_THRESHOLD_MILLIS) {
            val nextSlot = computeNextTriggerMillis(
                startAtMillis = startAtMillis,
                intervalMillis = intervalMillis,
                zoneId = zoneId,
                previousAttemptNumber = completedCalls.coerceAtLeast(1),
                referenceEndedAtMillis = nowMillis
            )
            return RebootAction.ArmAt(nextSlot)
        }
        return RebootAction.MarkMissedAttention("Missed scheduled window while phone was powered off")
    }

    private fun stepGridZoned(
        anchor: ZonedDateTime,
        intervalMillis: Long,
        step: Long
    ): ZonedDateTime {
        if (intervalMillis % DAY_MILLIS == 0L) {
            val daysPerInterval = intervalMillis / DAY_MILLIS
            return anchor.plusDays(daysPerInterval * step)
        }
        val secondsTotal = (intervalMillis / 1_000L) * step
        val millisRem = (intervalMillis % 1_000L) * step
        return anchor.plusSeconds(secondsTotal).plusNanos(millisRem * 1_000_000L)
    }

    fun safeZoneId(zoneIdString: String, fallback: ZoneId = ZoneId.systemDefault()): ZoneId =
        runCatching { ZoneId.of(zoneIdString) }.getOrDefault(fallback)
}
