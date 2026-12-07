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
        SELECT ca.*,
               s.contactName AS contactName,
               s.phoneNumberNormalized AS phoneNumberNormalized,
               s.taskType AS taskType,
               s.isTest AS isTest
        FROM call_attempts ca
        INNER JOIN schedules s ON ca.scheduleId = s.id
        WHERE (:includeTests = 1 OR s.isTest = 0)
        ORDER BY ca.id DESC
        LIMIT :limit
        """
    )
    fun observeHistoryRows(includeTests: Boolean = false, limit: Int = 200): Flow<List<AttemptHistoryRow>>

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
        SET outcome = 'SENDING',
            placedAtMillis = :placedAtMillis,
            smsPartCount = :partCount,
            smsSentState = :initialState,
            smsDeliveredState = :initialState
        WHERE id = :attemptId AND outcome = 'PENDING'
        """
    )
    suspend fun claimForSending(
        attemptId: Long,
        placedAtMillis: Long,
        partCount: Int,
        initialState: String
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET smsSentState = :smsSentState,
            smsDeliveredState = :smsDeliveredState,
            smsSentAtMillis = :smsSentAtMillis,
            smsDeliveredAtMillis = :smsDeliveredAtMillis
        WHERE id = :attemptId AND outcome IN ('SENDING', 'EVALUATING', 'SMS_SENT')
        """
    )
    suspend fun updateSmsPartStates(
        attemptId: Long,
        smsSentState: String,
        smsDeliveredState: String,
        smsSentAtMillis: Long?,
        smsDeliveredAtMillis: Long?
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = 'SMS_DELIVERED',
            smsDeliveredState = :smsDeliveredState,
            smsDeliveredAtMillis = :smsDeliveredAtMillis,
            endedAtMillis = COALESCE(endedAtMillis, :smsDeliveredAtMillis)
        WHERE id = :attemptId AND outcome = 'SMS_SENT'
        """
    )
    suspend fun upgradeSmsToDelivered(
        attemptId: Long,
        smsDeliveredState: String,
        smsDeliveredAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE call_attempts
        SET outcome = 'EVALUATING'
        WHERE id = :attemptId AND outcome IN ('DIALING', 'SENDING')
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
        WHERE s.status = 'ACTIVE' AND ca.outcome IN ('DIALING', 'SENDING', 'EVALUATING')
        """
    )
    suspend fun getOrphanedInFlightAttempts(): List<CallAttemptEntity>

    suspend fun getOrphanedDialingOrEvaluatingAttempts(): List<CallAttemptEntity> =
        getOrphanedInFlightAttempts()

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM call_attempts
            WHERE scheduleId = :scheduleId AND outcome IN ('DIALING', 'SENDING', 'EVALUATING')
        )
        """
    )
    suspend fun hasInFlightAttempt(scheduleId: Long): Boolean

    @Query("SELECT * FROM call_attempts WHERE outcome = 'DIALING' ORDER BY id DESC LIMIT 1")
    suspend fun getLatestDialingAttempt(): CallAttemptEntity?
}
