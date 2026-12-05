package com.adialer.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "diagnostic_logs",
    indices = [
        Index(value = ["timestampMillis"])
    ]
)
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val scheduleId: Long? = null,
    val attemptNumber: Int? = null,
    val category: String,
    val message: String
)
