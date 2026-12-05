package com.adialer.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticLogDao {

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMillis DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 500): Flow<List<DiagnosticLogEntity>>

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMillis DESC, id DESC LIMIT :limit")
    suspend fun getRecentSnapshot(limit: Int = 200): List<DiagnosticLogEntity>

    @Insert
    suspend fun insertRaw(log: DiagnosticLogEntity): Long

    @Query(
        """
        DELETE FROM diagnostic_logs
        WHERE id NOT IN (
            SELECT id FROM diagnostic_logs ORDER BY timestampMillis DESC, id DESC LIMIT 500
        )
        """
    )
    suspend fun trimToCap()

    @Transaction
    suspend fun appendAndTrim(log: DiagnosticLogEntity) {
        insertRaw(log)
        trimToCap()
    }

    @Query("DELETE FROM diagnostic_logs")
    suspend fun clearAll()
}
