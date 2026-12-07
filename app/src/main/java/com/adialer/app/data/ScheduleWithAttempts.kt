package com.adialer.app.data

import androidx.room.Embedded
import androidx.room.Relation

data class ScheduleWithAttempts(
    @Embedded val schedule: ScheduleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "scheduleId"
    )
    val attempts: List<CallAttemptEntity>
)

data class AttemptHistoryRow(
    @Embedded val attempt: CallAttemptEntity,
    val contactName: String?,
    val phoneNumberNormalized: String,
    val taskType: com.adialer.app.domain.ScheduleType = com.adialer.app.domain.ScheduleType.CALL,
    val isTest: Boolean = false
)
