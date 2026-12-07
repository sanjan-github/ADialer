package com.adialer.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.CallAttemptSnapshot

@Entity(
    tableName = "call_attempts",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["scheduleId", "attemptNumber"]),
        Index(value = ["matchedCallLogId"])
    ]
)
data class CallAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scheduleId: Long,
    val attemptNumber: Int,
    val scheduledAtMillis: Long,
    val triggeredAtMillis: Long? = null,
    val placedAtMillis: Long? = null,
    val endedAtMillis: Long? = null,
    val durationSeconds: Long? = null,
    val matchedCallLogId: Long? = null,
    val busyDeferralCount: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val smsPartCount: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "''")
    val smsSentState: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''")
    val smsDeliveredState: String = "",
    val smsSentAtMillis: Long? = null,
    val smsDeliveredAtMillis: Long? = null,
    val outcome: CallAttemptOutcome = CallAttemptOutcome.PENDING,
    val errorDetail: String? = null
) {
    fun toSnapshot(): CallAttemptSnapshot = CallAttemptSnapshot(
        id = id,
        scheduleId = scheduleId,
        attemptNumber = attemptNumber,
        scheduledAtMillis = scheduledAtMillis,
        placedAtMillis = placedAtMillis,
        busyDeferralCount = busyDeferralCount,
        outcome = outcome
    )
}
