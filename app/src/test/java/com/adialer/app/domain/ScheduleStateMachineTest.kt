package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ScheduleStateMachineTest {

    private val utc = ZoneId.of("UTC")

    private fun sampleSchedule(
        totalCalls: Int = 3,
        completedCalls: Int = 0,
        stopIfAnswered: Boolean = true,
        status: ScheduleStatus = ScheduleStatus.ACTIVE
    ) = ScheduleSnapshot(
        id = 1L,
        startAtMillis = 1_000_000L,
        nextTriggerAtMillis = 1_000_000L,
        zoneId = "UTC",
        totalCalls = totalCalls,
        completedCalls = completedCalls,
        intervalMillis = 60_000L,
        stopIfAnswered = stopIfAnswered,
        status = status
    )

    @Test
    fun `stopIfAnswered finishes schedule early when answered`() {
        val transition = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 5, stopIfAnswered = true),
            attemptNumber = 2,
            outcome = CallAttemptOutcome.ANSWERED_LIKELY,
            endedAtMillis = 1_080_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.COMPLETED_ANSWERED, transition.nextStatus)
        assertEquals(2, transition.newCompletedCalls)
        assertNull(transition.nextAttemptNumber)
        assertNull(transition.nextTriggerAtMillis)
    }

    @Test
    fun `always call N continues after answered call until N reached`() {
        val t1 = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 2, stopIfAnswered = false),
            attemptNumber = 1,
            outcome = CallAttemptOutcome.ANSWERED_LIKELY,
            endedAtMillis = 1_050_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.ACTIVE, t1.nextStatus)
        assertEquals(1, t1.newCompletedCalls)
        assertEquals(2, t1.nextAttemptNumber)
        assertEquals(1_110_000L, t1.nextTriggerAtMillis)

        val t2 = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 2, completedCalls = 1, stopIfAnswered = false),
            attemptNumber = 2,
            outcome = CallAttemptOutcome.UNANSWERED_OR_BUSY,
            endedAtMillis = 1_130_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.COMPLETED_ALL, t2.nextStatus)
        assertEquals(2, t2.newCompletedCalls)
        assertNull(t2.nextAttemptNumber)
    }

    @Test
    fun `skip consumes attempt slot and completes when final attempt skipped`() {
        val midSkip = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 2),
            attemptNumber = 1,
            outcome = CallAttemptOutcome.SKIPPED,
            endedAtMillis = 1_005_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.ACTIVE, midSkip.nextStatus)
        assertEquals(1, midSkip.newCompletedCalls)
        assertEquals(2, midSkip.nextAttemptNumber)

        val finalSkip = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 2, completedCalls = 1),
            attemptNumber = 2,
            outcome = CallAttemptOutcome.SKIPPED,
            endedAtMillis = 1_065_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.COMPLETED_ALL, finalSkip.nextStatus)
        assertEquals(2, finalSkip.newCompletedCalls)
    }

    @Test
    fun `user stop cancels sequence and permission failure pauses as attention needed`() {
        val stop = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 5, completedCalls = 1),
            attemptNumber = 2,
            outcome = CallAttemptOutcome.CANCELLED_BY_USER,
            endedAtMillis = 1_020_000L,
            fallbackZoneId = utc
        )!!
        assertEquals(ScheduleStatus.CANCELLED, stop.nextStatus)
        assertEquals(1, stop.newCompletedCalls)

        val perm = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(totalCalls = 5, completedCalls = 1),
            attemptNumber = 2,
            outcome = CallAttemptOutcome.FAILED_PERMISSION,
            endedAtMillis = 1_020_000L,
            fallbackZoneId = utc,
            errorMessage = "CALL_PHONE denied"
        )!!
        assertEquals(ScheduleStatus.ATTENTION_NEEDED, perm.nextStatus)
        assertEquals("CALL_PHONE denied", perm.lastError)
    }

    @Test
    fun `terminal schedule ignores late completion callbacks`() {
        val ignored = ScheduleStateMachine.onAttemptTerminal(
            schedule = sampleSchedule(status = ScheduleStatus.CANCELLED),
            attemptNumber = 1,
            outcome = CallAttemptOutcome.UNANSWERED_OR_BUSY,
            endedAtMillis = 1_020_000L,
            fallbackZoneId = utc
        )
        assertNull(ignored)
    }

    @Test
    fun `busy line caps at 5 deferrals with 30s then 60s backoff`() {
        val d1 = ScheduleStateMachine.evaluateBusyLine(0, 100_000L) as BusyLineDecision.Defer
        assertEquals(130_000L, d1.nextTriggerAtMillis)
        assertEquals(1, d1.nextDeferralCount)

        val d3 = ScheduleStateMachine.evaluateBusyLine(2, 100_000L) as BusyLineDecision.Defer
        assertEquals(160_000L, d3.nextTriggerAtMillis)
        assertEquals(3, d3.nextDeferralCount)

        val exhausted = ScheduleStateMachine.evaluateBusyLine(5, 100_000L)
        assertTrue(exhausted is BusyLineDecision.Exhausted)
    }

    @Test
    fun `orphaned attempt recovery handles null placedAt, matched duration, and unknown call log`() {
        assertEquals(
            CallAttemptOutcome.FAILED_TELECOM,
            ScheduleStateMachine.resolveOrphanedAttemptOutcome(null, null)
        )
        assertEquals(
            CallAttemptOutcome.UNKNOWN_CALL_LOG,
            ScheduleStateMachine.resolveOrphanedAttemptOutcome(1000L, null)
        )
        assertEquals(
            CallAttemptOutcome.ANSWERED_LIKELY,
            ScheduleStateMachine.resolveOrphanedAttemptOutcome(1000L, 12L)
        )
        assertEquals(
            CallAttemptOutcome.UNANSWERED_OR_BUSY,
            ScheduleStateMachine.resolveOrphanedAttemptOutcome(1000L, 0L)
        )
    }
}
