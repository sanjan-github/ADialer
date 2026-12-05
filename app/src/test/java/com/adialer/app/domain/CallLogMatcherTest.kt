package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallLogMatcherTest {

    private val suffixComparator = NumberComparator { a, b ->
        val da = PhoneValidator.normalize(a).removePrefix("+")
        val db = PhoneValidator.normalize(b).removePrefix("+")
        da == db || (da.length >= 7 && db.length >= 7 && da.takeLast(10) == db.takeLast(10))
    }

    @Test
    fun `excludes prior manual call older than 1500ms before placedAt`() {
        val placedAt = 100_000L
        val entries = listOf(
            CallLogEntry(id = 10L, number = "+15551234567", type = 2, dateMillis = placedAt - 4_000L, durationSeconds = 45L)
        )
        val match = CallLogMatcher.findMatchingCall(
            entries = entries,
            targetNumber = "+15551234567",
            placedAtMillis = placedAt,
            excludedCallLogIds = emptySet(),
            comparator = suffixComparator
        )
        assertNull(match)
    }

    @Test
    fun `excludes call log id already matched by prior attempt and matches fresh attempt`() {
        val placedAt = 200_000L
        val entries = listOf(
            CallLogEntry(id = 10L, number = "5551234567", type = 2, dateMillis = placedAt - 1_000L, durationSeconds = 0L),
            CallLogEntry(id = 11L, number = "+1 555-123-4567", type = 2, dateMillis = placedAt + 200L, durationSeconds = 18L)
        )
        val match = CallLogMatcher.findMatchingCall(
            entries = entries,
            targetNumber = "+15551234567",
            placedAtMillis = placedAt,
            excludedCallLogIds = setOf(10L),
            comparator = suffixComparator
        )
        assertEquals(11L, match?.id)
        assertEquals(18L, match?.durationSeconds)
    }

    @Test
    fun `ignores incoming calls and wrong target numbers`() {
        val placedAt = 300_000L
        val entries = listOf(
            CallLogEntry(id = 20L, number = "+15551234567", type = 1, dateMillis = placedAt + 500L, durationSeconds = 30L),
            CallLogEntry(id = 21L, number = "+15559999999", type = 2, dateMillis = placedAt + 600L, durationSeconds = 12L)
        )
        val match = CallLogMatcher.findMatchingCall(
            entries = entries,
            targetNumber = "+15551234567",
            placedAtMillis = placedAt,
            excludedCallLogIds = emptySet(),
            comparator = suffixComparator
        )
        assertNull(match)
    }
}
