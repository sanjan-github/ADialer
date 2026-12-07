package com.adialer.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adialer.app.domain.ScheduleSnapshot
import com.adialer.app.domain.ScheduleStatus

@Entity(
    tableName = "schedules",
    indices = [
        Index(value = ["status", "nextTriggerAtMillis"]),
        Index(value = ["isTest"])
    ]
)
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @androidx.room.ColumnInfo(defaultValue = "'CALL'")
    val taskType: com.adialer.app.domain.ScheduleType = com.adialer.app.domain.ScheduleType.CALL,
    val contactName: String?,
    val phoneNumberRaw: String,
    val phoneNumberNormalized: String,
    val messageBody: String? = null,
    val startAtMillis: Long,
    val nextTriggerAtMillis: Long?,
    val zoneId: String,
    val totalCalls: Int,
    val completedCalls: Int = 0,
    val intervalMillis: Long,
    val stopIfAnswered: Boolean,
    val simSlotIndex: Int? = null,
    val subscriptionId: Int? = null,
    val chimeEnabled: Boolean = true,
    val speakerphoneEnabled: Boolean = false,
    val cancelShieldSeconds: Int = 3,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isTest: Boolean = false,
    val status: ScheduleStatus = ScheduleStatus.ACTIVE,
    val lastError: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toSnapshot(): ScheduleSnapshot = ScheduleSnapshot(
        id = id,
        startAtMillis = startAtMillis,
        nextTriggerAtMillis = nextTriggerAtMillis,
        zoneId = zoneId,
        totalCalls = totalCalls,
        completedCalls = completedCalls,
        intervalMillis = intervalMillis,
        stopIfAnswered = stopIfAnswered,
        status = status,
        taskType = taskType
    )
}
