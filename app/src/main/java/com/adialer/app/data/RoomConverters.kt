package com.adialer.app.data

import androidx.room.TypeConverter
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType

class RoomConverters {
    @TypeConverter
    fun fromScheduleType(type: ScheduleType): String = type.name

    @TypeConverter
    fun toScheduleType(value: String): ScheduleType =
        ScheduleType.entries.firstOrNull { it.name == value } ?: ScheduleType.CALL

    @TypeConverter
    fun fromScheduleStatus(status: ScheduleStatus): String = status.name

    @TypeConverter
    fun toScheduleStatus(value: String): ScheduleStatus =
        ScheduleStatus.entries.firstOrNull { it.name == value } ?: ScheduleStatus.ATTENTION_NEEDED

    @TypeConverter
    fun fromAttemptOutcome(outcome: CallAttemptOutcome): String = outcome.name

    @TypeConverter
    fun toAttemptOutcome(value: String): CallAttemptOutcome =
        CallAttemptOutcome.entries.firstOrNull { it.name == value } ?: CallAttemptOutcome.UNKNOWN_CALL_LOG
}
