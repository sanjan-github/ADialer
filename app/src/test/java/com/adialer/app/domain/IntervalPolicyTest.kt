package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class IntervalPolicyTest {

    @Test
    fun `validateStartTime honors full 59999ms minute boundary grace and clamps forward`() {
        val now = 1_700_000_059_999L
        val sameMinuteStart = 1_700_000_000_000L // 59_999ms ago (e.g. TimePicker chose HH:mm:00 at HH:mm:59.999)
        val res = IntervalPolicy.validateStartTime(sameMinuteStart, now)
        assertTrue(res is StartTimeValidation.Valid)
        assertEquals(now + IntervalPolicy.SAME_MINUTE_CLAMP_OFFSET_MILLIS, (res as StartTimeValidation.Valid).triggerAtMillis)

        val tooOld = now - 60_000L
        assertTrue(IntervalPolicy.validateStartTime(tooOld, now) is StartTimeValidation.Invalid)
    }

    @Test
    fun `short interval under 15m schedules cooldown from callEndedAt`() {
        val start = 1_700_000_000_000L
        val interval = 30_000L
        val longCallEndedAt = start + 180_000L // 3 min call outlasted 30s interval
        val next = IntervalPolicy.computeNextTriggerMillis(
            startAtMillis = start,
            intervalMillis = interval,
            zoneId = ZoneId.of("UTC"),
            previousAttemptNumber = 1,
            referenceEndedAtMillis = longCallEndedAt
        )
        assertEquals(longCallEndedAt + 30_000L, next)
    }

    @Test
    fun `long interval 15m or more steps drift-free grid past callEndedAt plus 10s`() {
        val zone = ZoneId.of("UTC")
        val start = ZonedDateTime.of(2026, 12, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val interval = 30L * 60_000L // 30 minutes

        // Normal 2-min call ended at 09:02 -> next grid slot is 09:30 (step 1)
        val nextNormal = IntervalPolicy.computeNextTriggerMillis(
            startAtMillis = start,
            intervalMillis = interval,
            zoneId = zone,
            previousAttemptNumber = 1,
            referenceEndedAtMillis = start + 2L * 60_000L
        )
        assertEquals(start + 30L * 60_000L, nextNormal)

        // Call lasted until 09:29:55 -> +10s clearance = 09:30:05 -> skips 09:30 slot, jumps to 10:00 (step 2)
        val nextSkipped = IntervalPolicy.computeNextTriggerMillis(
            startAtMillis = start,
            intervalMillis = interval,
            zoneId = zone,
            previousAttemptNumber = 1,
            referenceEndedAtMillis = start + 29L * 60_000L + 55_000L
        )
        assertEquals(start + 60L * 60_000L, nextSkipped)
    }

    @Test
    fun `daily interval preserves local wall-clock hour across DST spring-forward`() {
        val zone = ZoneId.of("America/New_York")
        // 2026-03-07 09:00 EST -> DST spring-forward happens 2026-03-08 02:00 -> next call should be 2026-03-08 09:00 EDT
        val day1 = ZonedDateTime.of(2026, 3, 7, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val nextDayMillis = IntervalPolicy.computeNextTriggerMillis(
            startAtMillis = day1,
            intervalMillis = 86_400_000L,
            zoneId = zone,
            previousAttemptNumber = 1,
            referenceEndedAtMillis = day1 + 30_000L
        )
        val nextZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nextDayMillis), zone)
        assertEquals(8, nextZdt.dayOfMonth)
        assertEquals(9, nextZdt.hour)
        assertEquals(0, nextZdt.minute)
    }

    @Test
    fun `reboot decision staggers short overdue within 10m and flags old short cadences`() {
        val zone = ZoneId.of("UTC")
        val now = 2_000_000_000L

        // 5m overdue on 1m interval -> stagger index 2 -> now + 10s + 30s
        val withinGrace = IntervalPolicy.computeRebootDecision(
            nextTriggerAtMillis = now - 5L * 60_000L,
            startAtMillis = now - 10L * 60_000L,
            intervalMillis = 60_000L,
            zoneId = zone,
            completedCalls = 1,
            nowMillis = now,
            staggerIndex = 2
        )
        assertEquals(RebootAction.ArmAt(now + 10_000L + 30_000L), withinGrace)

        // 20m overdue on 1m interval -> MarkMissedAttention
        val expiredShort = IntervalPolicy.computeRebootDecision(
            nextTriggerAtMillis = now - 20L * 60_000L,
            startAtMillis = now - 25L * 60_000L,
            intervalMillis = 60_000L,
            zoneId = zone,
            completedCalls = 1,
            nowMillis = now,
            staggerIndex = 0
        )
        assertTrue(expiredShort is RebootAction.MarkMissedAttention)

        // 2 hours overdue on 1h interval -> advance to next future grid slot
        val expiredHourly = IntervalPolicy.computeRebootDecision(
            nextTriggerAtMillis = now - 2L * 3_600_000L,
            startAtMillis = now - 3L * 3_600_000L,
            intervalMillis = 3_600_000L,
            zoneId = zone,
            completedCalls = 1,
            nowMillis = now,
            staggerIndex = 0
        )
        assertTrue(expiredHourly is RebootAction.ArmAt)
        assertTrue((expiredHourly as RebootAction.ArmAt).triggerAtMillis >= now + 10_000L)
    }
}
