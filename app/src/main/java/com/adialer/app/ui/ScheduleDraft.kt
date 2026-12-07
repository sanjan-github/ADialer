package com.adialer.app.ui

import com.adialer.app.data.AppSettings
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.domain.ScheduleType
import com.adialer.app.telephony.SimSlotInfo

data class ScheduleDraft(
    val editingScheduleId: Long? = null,
    val taskType: ScheduleType = ScheduleType.CALL,
    val contactName: String? = null,
    val phoneRaw: String = "",
    val messageBody: String = "",
    val startAtMillis: Long,
    val totalCount: Int = 3,
    val intervalValue: Int = 5,
    val intervalUnit: IntervalUnit = IntervalUnit.MINUTES,
    val stopIfAnswered: Boolean = true,
    val simSlotIndex: Int? = null,
    val subscriptionId: Int? = null,
    val chimeEnabled: Boolean = true,
    val speakerphoneEnabled: Boolean = false,
    val cancelShieldSeconds: Int = 3,
    val isTest: Boolean = false,
    val quickOffsetMillis: Long? = null
) {
    companion object {
        fun blank(
            settings: AppSettings,
            availableSims: List<SimSlotInfo>,
            nowMillis: Long,
            isTest: Boolean = false,
            initialType: ScheduleType = ScheduleType.CALL
        ): ScheduleDraft {
            val resolvedSim = settings.defaultSimSubscriptionId?.let { defId ->
                availableSims.firstOrNull { it.subscriptionId == defId }
            }
            val startAt = if (isTest) nowMillis + 10_000L else nowMillis + 120_000L
            return ScheduleDraft(
                editingScheduleId = null,
                taskType = initialType,
                startAtMillis = startAt,
                totalCount = if (isTest) 1 else settings.defaultTotalRepeats,
                intervalValue = settings.defaultIntervalValue,
                intervalUnit = settings.defaultIntervalUnit,
                stopIfAnswered = if (initialType == ScheduleType.SMS) false else settings.defaultStopIfAnswered,
                simSlotIndex = resolvedSim?.slotIndex,
                subscriptionId = resolvedSim?.subscriptionId,
                chimeEnabled = if (initialType == ScheduleType.SMS) false else settings.defaultChimeEnabled,
                speakerphoneEnabled = if (initialType == ScheduleType.SMS) false else settings.defaultSpeakerphoneEnabled,
                cancelShieldSeconds = if (initialType == ScheduleType.SMS) 0 else settings.defaultCancelShieldSeconds,
                isTest = isTest,
                quickOffsetMillis = if (isTest) 10_000L else null
            )
        }

        fun fromEditing(entity: ScheduleEntity): ScheduleDraft {
            val (ivalVal, ivalUnit) = decomposeInterval(entity.intervalMillis)
            return ScheduleDraft(
                editingScheduleId = entity.id,
                taskType = entity.taskType,
                contactName = entity.contactName,
                phoneRaw = entity.phoneNumberNormalized.ifBlank { entity.phoneNumberRaw },
                messageBody = entity.messageBody.orEmpty(),
                startAtMillis = entity.nextTriggerAtMillis ?: entity.startAtMillis,
                totalCount = entity.totalCalls,
                intervalValue = ivalVal,
                intervalUnit = ivalUnit,
                stopIfAnswered = entity.stopIfAnswered,
                simSlotIndex = entity.simSlotIndex,
                subscriptionId = entity.subscriptionId,
                chimeEnabled = entity.chimeEnabled,
                speakerphoneEnabled = entity.speakerphoneEnabled,
                cancelShieldSeconds = entity.cancelShieldSeconds,
                isTest = entity.isTest,
                quickOffsetMillis = null
            )
        }

        fun fromRepeat(
            entity: ScheduleEntity,
            availableSims: List<SimSlotInfo>,
            nowMillis: Long
        ): ScheduleDraft {
            val (ivalVal, ivalUnit) = decomposeInterval(entity.intervalMillis)
            val matchedSim = entity.subscriptionId?.let { subId ->
                availableSims.firstOrNull { it.subscriptionId == subId }
            }
            return ScheduleDraft(
                editingScheduleId = null,
                taskType = entity.taskType,
                contactName = entity.contactName,
                phoneRaw = entity.phoneNumberNormalized.ifBlank { entity.phoneNumberRaw },
                messageBody = entity.messageBody.orEmpty(),
                startAtMillis = nowMillis + 120_000L,
                totalCount = entity.totalCalls.coerceAtLeast(1),
                intervalValue = ivalVal,
                intervalUnit = ivalUnit,
                stopIfAnswered = entity.stopIfAnswered,
                simSlotIndex = matchedSim?.slotIndex,
                subscriptionId = matchedSim?.subscriptionId,
                chimeEnabled = entity.chimeEnabled,
                speakerphoneEnabled = entity.speakerphoneEnabled,
                cancelShieldSeconds = entity.cancelShieldSeconds,
                isTest = false,
                quickOffsetMillis = null
            )
        }

        private fun decomposeInterval(intervalMillis: Long): Pair<Int, IntervalUnit> {
            val ordered = listOf(IntervalUnit.DAYS, IntervalUnit.HOURS, IntervalUnit.MINUTES, IntervalUnit.SECONDS)
            for (unit in ordered) {
                if (intervalMillis >= unit.unitMillis && intervalMillis % unit.unitMillis == 0L) {
                    return (intervalMillis / unit.unitMillis).toInt().coerceAtLeast(1) to unit
                }
            }
            return (intervalMillis / 1_000L).toInt().coerceAtLeast(1) to IntervalUnit.SECONDS
        }
    }
}
