package com.adialer.app.domain

fun interface NumberComparator {
    fun areSameNumber(candidate: String, target: String): Boolean
}

data class CallLogEntry(
    val id: Long,
    val number: String?,
    val type: Int,
    val dateMillis: Long,
    val durationSeconds: Long
)

/**
 * Pure matching logic that deduplicates already-claimed CallLog rows (`Calls._ID`)
 * and limits matching strictly to calls started around or after `placedAtMillis`.
 */
object CallLogMatcher {

    const val OUTGOING_CALL_TYPE = 2
    const val LOOKBACK_TOLERANCE_MILLIS = 1_500L

    fun findMatchingCall(
        entries: List<CallLogEntry>,
        targetNumber: String,
        placedAtMillis: Long,
        excludedCallLogIds: Set<Long>,
        comparator: NumberComparator
    ): CallLogEntry? {
        val minDate = placedAtMillis - LOOKBACK_TOLERANCE_MILLIS
        return entries
            .asSequence()
            .filter { it.type == OUTGOING_CALL_TYPE }
            .filter { it.dateMillis >= minDate }
            .filter { it.id !in excludedCallLogIds }
            .filter { entry ->
                val raw = entry.number?.trim().orEmpty()
                raw.isNotEmpty() && comparator.areSameNumber(raw, targetNumber)
            }
            .sortedByDescending { it.dateMillis }
            .firstOrNull()
    }
}
