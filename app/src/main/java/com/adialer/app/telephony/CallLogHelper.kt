package com.adialer.app.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.adialer.app.data.CallAttemptDao
import com.adialer.app.domain.CallLogEntry
import com.adialer.app.domain.CallLogMatcher
import com.adialer.app.domain.NumberComparator
import kotlinx.coroutines.delay

sealed interface CallLogPollResult {
    data class Matched(val entry: CallLogEntry) : CallLogPollResult
    data object NotFound : CallLogPollResult
    data object PermissionMissing : CallLogPollResult
}

/**
 * Safely polls CallLog.Calls using parameterized SQL queries, Calls._ID deduplication,
 * and normalized number comparison.
 */
class CallLogHelper(
    private val context: Context,
    private val callAttemptDao: CallAttemptDao,
    private val numberComparator: NumberComparator
) {

    fun hasReadCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun pollForAttemptOutcome(
        targetNumber: String,
        placedAtMillis: Long,
        isOneShot: Boolean = false,
        maxPollAttempts: Int = DEFAULT_POLL_ATTEMPTS,
        initialSettleMillis: Long = DEFAULT_INITIAL_SETTLE_MILLIS,
        pollStepMillis: Long = DEFAULT_POLL_STEP_MILLIS
    ): CallLogPollResult {
        if (!hasReadCallLogPermission()) {
            return CallLogPollResult.PermissionMissing
        }
        val excludedIds = callAttemptDao.getMatchedCallLogIds().toSet()
        if (isOneShot) {
            return queryOnce(targetNumber, placedAtMillis, excludedIds)
        }

        delay(initialSettleMillis)
        repeat(maxPollAttempts) { idx ->
            when (val res = queryOnce(targetNumber, placedAtMillis, excludedIds)) {
                is CallLogPollResult.Matched -> return res
                CallLogPollResult.PermissionMissing -> return res
                CallLogPollResult.NotFound -> if (idx < maxPollAttempts - 1) delay(pollStepMillis)
            }
        }
        return CallLogPollResult.NotFound
    }

    @SuppressLint("MissingPermission")
    private fun queryOnce(
        targetNumber: String,
        placedAtMillis: Long,
        excludedIds: Set<Long>
    ): CallLogPollResult {
        if (!hasReadCallLogPermission()) return CallLogPollResult.PermissionMissing
        val minDate = (placedAtMillis - CallLogMatcher.LOOKBACK_TOLERANCE_MILLIS).toString()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )
        val selection = "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?"
        val selectionArgs = arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), minDate)
        val sortOrder = "${CallLog.Calls.DATE} DESC"

        val entries = mutableListOf<CallLogEntry>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                var count = 0
                while (cursor.moveToNext() && count < 15) {
                    entries += CallLogEntry(
                        id = cursor.getLong(idIdx),
                        number = cursor.getString(numIdx),
                        type = cursor.getInt(typeIdx),
                        dateMillis = cursor.getLong(dateIdx),
                        durationSeconds = cursor.getLong(durIdx)
                    )
                    count++
                }
            }
        } catch (_: SecurityException) {
            return CallLogPollResult.PermissionMissing
        } catch (_: SQLiteException) {
            return CallLogPollResult.NotFound
        }

        val matched = CallLogMatcher.findMatchingCall(
            entries = entries,
            targetNumber = targetNumber,
            placedAtMillis = placedAtMillis,
            excludedCallLogIds = excludedIds,
            comparator = numberComparator
        )
        return if (matched != null) CallLogPollResult.Matched(matched) else CallLogPollResult.NotFound
    }

    companion object {
        const val DEFAULT_INITIAL_SETTLE_MILLIS = 500L
        const val DEFAULT_POLL_ATTEMPTS = 15
        const val DEFAULT_POLL_STEP_MILLIS = 300L
    }
}
