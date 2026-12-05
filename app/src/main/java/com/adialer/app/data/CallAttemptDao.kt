package com.adialer.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.adialer.app.domain.CallAttemptOutcome
import kotlinx.coroutines.flow.Flow

@Dao
interface CallAttemptDao {

    @Insert
    suspend fun insert(attempt: CallAttemptEntity): Long

    @Query("SELECT * FROM call_attempts WHERE id = :attemptId")
    suspend fun getById(attemptId: Long): CallAttemptEntity?

    @Query("SELECT * FROM call_attempts WHERE scheduleId = :scheduleId ORDER BY attemptNumber DESC, id DESC LIMIT 1")
    suspend fun getLatestForSchedule(scheduleId: Long): CallAttemptEntity?

    @Query("SELECT * FROM call_attempts WHERE scheduleId = :scheduleId AND outcome = 'PENDING' ORDER BY attemptNumber DESC, id DESC LIMIT 1")
    suspend fun getPendingForSchedule(scheduleId: Long): CallAttemptEntity?

    @Query("SELECT * FROM call_attempts WHERE scheduleId = :scheduleId AND outcome = 'DIALING' ORDER BY attemptNumber DESC, id DESC LIMIT 1")
    suspend fun getDialingForSchedule(scheduleId: Long): CallAttemptEntity?

    @Query("SELECT matchedCallLogId FROM call_attempts WHERE matchedCallLogId IS NOT NULL")
    suspend fun getMatchedCallLogIds(): List<Long>

    @Query(
        """
        SELECT ca.*, s.contactName AS contactName, s.phoneNumberNormalized AS phoneNumberNormalized
        FROM call_attempts ca
        INNER JOIN schedules s ON ca.scheduleId = s.id
        ORDER BY ca.id DESC
        LIMIT :limit
        """
    )
    fun observeHistoryRows(limit: Int = 200): Flow<List<AttemptHistoryRow>>

    @Query(
        """
        UPDATE call_attempts
        SET outcome = 'DIALING',
            triggeredAtMillis = COALESCE(triggeredAtMillis, :triggeredAtMillis),
            placedAtMillis = :placedAtMillis
        WHERE id = :attemptId AND outcome = 'PENDING'
        """
    )
    suspend fun claimForDialing(
        attemptId: Long,
        triggeredAtMillis: Long,
        placedAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = 'EVALUATING'
        WHERE id = :attemptId AND outcome = 'DIALING'
        """
    )
    suspend fun claimForEvaluation(attemptId: Long): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = :outcome,
            endedAtMillis = :endedAtMillis,
            durationSeconds = :durationSeconds,
            matchedCallLogId = :matchedCallLogId,
            errorDetail = :errorDetail
        WHERE id = :attemptId AND outcome = 'EVALUATING'
        """
    )
    suspend fun finishEvaluation(
        attemptId: Long,
        outcome: CallAttemptOutcome,
        endedAtMillis: Long,
        durationSeconds: Long?,
        matchedCallLogId: Long?,
        errorDetail: String?
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = :outcome,
            endedAtMillis = :endedAtMillis,
            errorDetail = :errorDetail
        WHERE id = :attemptId AND outcome = 'PENDING'
        """
    )
    suspend fun markPendingTerminal(
        attemptId: Long,
        outcome: CallAttemptOutcome,
        endedAtMillis: Long,
        errorDetail: String?
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET scheduledAtMillis = :newScheduledAtMillis,
            busyDeferralCount = :newDeferralCount,
            errorDetail = :errorDetail
        WHERE id = :attemptId AND outcome = 'PENDING'
        """
    )
    suspend fun deferBusyAttempt(
        attemptId: Long,
        newScheduledAtMillis: Long,
        newDeferralCount: Int,
        errorDetail: String?
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = 'CANCELLED_BY_USER',
            endedAtMillis = :endedAtMillis
        WHERE scheduleId = :scheduleId AND outcome = 'PENDING'
        """
    )
    suspend fun cancelPendingForSchedule(
        scheduleId: Long,
        endedAtMillis: Long
    ): Int

    @Query(
        """
        SELECT ca.* FROM call_attempts ca
        INNER JOIN schedules s ON ca.scheduleId = s.id
        WHERE s.status = 'ACTIVE' AND ca.outcome IN ('DIALING', 'EVALUATING')
        """
    )
    suspend fun getOrphanedDialingOrEvaluatingAttempts(): List<CallAttemptEntity>

    @Query("SELECT * FROM call_attempts WHERE outcome = 'DIALING' ORDER BY id DESC LIMIT 1")
    suspend fun getLatestDialingAttempt(): CallAttemptEntity?
}
