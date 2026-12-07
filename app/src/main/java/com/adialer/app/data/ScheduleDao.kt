package com.adialer.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.adialer.app.domain.ScheduleStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {

    @Transaction
    @Query(
        """
        SELECT * FROM schedules
        WHERE (:includeTests = 1 OR isTest = 0 OR status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED'))
        ORDER BY
            CASE
                WHEN status = 'ACTIVE' THEN 0
                WHEN status = 'ATTENTION_NEEDED' THEN 1
                WHEN status = 'PAUSED' THEN 2
                ELSE 3
            END ASC,
            CASE WHEN status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')
                THEN COALESCE(nextTriggerAtMillis, updatedAtMillis)
            END ASC,
            CASE WHEN status NOT IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')
                THEN updatedAtMillis
            END DESC,
            id DESC
        """
    )
    fun observeAllWithAttempts(includeTests: Boolean = false): Flow<List<ScheduleWithAttempts>>

    @Query("SELECT * FROM schedules WHERE id = :scheduleId")
    suspend fun getById(scheduleId: Long): ScheduleEntity?

    @Query("SELECT * FROM schedules WHERE status = 'ACTIVE' ORDER BY nextTriggerAtMillis ASC")
    suspend fun getActiveSchedules(): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE isTest = 1 AND status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')")
    suspend fun getNonTerminalTestSchedules(): List<ScheduleEntity>

    @Insert
    suspend fun insert(schedule: ScheduleEntity): Long

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Query(
        """
        UPDATE schedules
        SET nextTriggerAtMillis = :nextTriggerAtMillis,
            status = :status,
            completedCalls = :completedCalls,
            lastError = :lastError,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :scheduleId AND status = 'ACTIVE'
        """
    )
    suspend fun updateAfterAttemptIfActive(
        scheduleId: Long,
        nextTriggerAtMillis: Long?,
        status: ScheduleStatus,
        completedCalls: Int,
        lastError: String?,
        updatedAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE schedules
        SET status = :status,
            nextTriggerAtMillis = :nextTriggerAtMillis,
            lastError = :lastError,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :scheduleId
        """
    )
    suspend fun updateStatus(
        scheduleId: Long,
        status: ScheduleStatus,
        nextTriggerAtMillis: Long?,
        lastError: String?,
        updatedAtMillis: Long
    ): Int

    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteById(scheduleId: Long)

    @Query("DELETE FROM schedules WHERE status IN ('COMPLETED_ALL', 'COMPLETED_ANSWERED', 'CANCELLED')")
    suspend fun clearHistory()
}
