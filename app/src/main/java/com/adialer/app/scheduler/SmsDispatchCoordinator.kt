package com.adialer.app.scheduler

import android.app.Activity
import android.telephony.SmsManager
import com.adialer.app.data.CallAttemptDao
import com.adialer.app.data.ScheduleDao
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.Clock
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.domain.SmsSegmentCalculator
import com.adialer.app.telephony.SmsGateway
import com.adialer.app.telephony.SmsSendDispatchResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SmsDispatchCoordinator(
    private val scheduleEngine: ScheduleEngine,
    private val scheduleDao: ScheduleDao,
    private val attemptDao: CallAttemptDao,
    private val smsGateway: SmsGateway,
    private val notificationGateway: ScheduleNotificationGateway,
    private val alarmGateway: AlarmGateway,
    private val clock: Clock,
    private val notifySmsResult: (ScheduleEntity, Int, Boolean, String?) -> Unit = { _, _, _, _ -> }
) {
    private val smsReceiptMutex = Mutex()

    suspend fun dispatchScheduledSms(scheduleId: Long, requestedAttemptId: Long?) {
        val schedule = scheduleDao.getById(scheduleId) ?: return
        if (schedule.status != ScheduleStatus.ACTIVE || schedule.taskType != ScheduleType.SMS) return
        val body = schedule.messageBody?.trim()?.takeIf { it.isNotEmpty() } ?: run {
            scheduleEngine.logDiagnostic(scheduleId, null, "SMS", "Message schedule missing message body")
            return
        }

        val targetAttempt = if (requestedAttemptId != null && requestedAttemptId > 0L) {
            attemptDao.getById(requestedAttemptId)
        } else {
            attemptDao.getPendingForSchedule(scheduleId)
        } ?: return

        if (targetAttempt.scheduleId != scheduleId || targetAttempt.outcome != CallAttemptOutcome.PENDING) {
            return
        }

        val estimatedParts = SmsSegmentCalculator.analyze(body).segmentCount.coerceAtLeast(1)

        smsReceiptMutex.withLock {
            val claimed = scheduleEngine.claimForSending(scheduleId, targetAttempt.id, estimatedParts)
            if (!claimed) return

            val dispatchResult = smsGateway.sendSms(
                scheduleId = scheduleId,
                attemptId = targetAttempt.id,
                phoneNumber = schedule.phoneNumberNormalized,
                messageBody = body,
                subscriptionId = schedule.subscriptionId
            )

            when (dispatchResult) {
                is SmsSendDispatchResult.Dispatched -> {
                    val actualParts = dispatchResult.partCount.coerceAtLeast(1)
                    if (actualParts != estimatedParts) {
                        val resizedState = "P".repeat(actualParts)
                        attemptDao.updateSmsPartStates(
                            attemptId = targetAttempt.id,
                            smsSentState = resizedState,
                            smsDeliveredState = resizedState,
                            smsSentAtMillis = null,
                            smsDeliveredAtMillis = null
                        )
                    }
                    alarmGateway.scheduleFallbackTimeout(
                        scheduleId = scheduleId,
                        attemptId = targetAttempt.id,
                        attemptNumber = targetAttempt.attemptNumber,
                        triggerAtMillis = clock.nowMillis() + SMS_RECEIPT_TIMEOUT_MILLIS
                    )
                }

                is SmsSendDispatchResult.PermissionMissing -> {
                    scheduleEngine.failInFlightAttemptImmediately(
                        scheduleId = scheduleId,
                        attemptId = targetAttempt.id,
                        outcome = CallAttemptOutcome.FAILED_PERMISSION,
                        errorDetail = dispatchResult.detail
                    )
                }

                is SmsSendDispatchResult.Failure -> {
                    scheduleEngine.failInFlightAttemptImmediately(
                        scheduleId = scheduleId,
                        attemptId = targetAttempt.id,
                        outcome = CallAttemptOutcome.FAILED_SMS,
                        errorDetail = dispatchResult.reason
                    )
                    if (!schedule.isTest) {
                        notifySmsResult(schedule, targetAttempt.attemptNumber, false, dispatchResult.reason)
                    }
                }
            }
        }
    }

    suspend fun onSmsReceipt(
        scheduleId: Long,
        attemptId: Long,
        partIndex: Int,
        isDelivery: Boolean,
        resultCode: Int
    ) {
        if (partIndex < 0) return
        smsReceiptMutex.withLock {
            val attempt = attemptDao.getById(attemptId) ?: return
            if (attempt.scheduleId != scheduleId) return
            if (attempt.outcome != CallAttemptOutcome.SENDING && attempt.outcome != CallAttemptOutcome.SMS_SENT) {
                return
            }

            val now = clock.nowMillis()
            val expectedLen = maxOf(attempt.smsSentState.length, attempt.smsPartCount, partIndex + 1)
            val sentChars = attempt.smsSentState.padEnd(expectedLen, 'P').toCharArray()
            val delivChars = attempt.smsDeliveredState.padEnd(expectedLen, 'P').toCharArray()

            if (!isDelivery) {
                if (attempt.outcome != CallAttemptOutcome.SENDING) return
                if (sentChars[partIndex] == 'P') {
                    sentChars[partIndex] = if (resultCode == Activity.RESULT_OK) 'S' else 'F'
                }
                val newSentState = String(sentChars)
                val newDelivState = String(delivChars)
                val sentAt = attempt.smsSentAtMillis ?: now

                if (sentChars.any { it == 'P' }) {
                    attemptDao.updateSmsPartStates(
                        attemptId = attemptId,
                        smsSentState = newSentState,
                        smsDeliveredState = newDelivState,
                        smsSentAtMillis = sentAt,
                        smsDeliveredAtMillis = attempt.smsDeliveredAtMillis
                    )
                    return
                }

                attemptDao.updateSmsPartStates(
                    attemptId = attemptId,
                    smsSentState = newSentState,
                    smsDeliveredState = newDelivState,
                    smsSentAtMillis = sentAt,
                    smsDeliveredAtMillis = attempt.smsDeliveredAtMillis
                )

                val allSentOk = sentChars.isNotEmpty() && sentChars.all { it == 'S' }
                val schedule = scheduleDao.getById(scheduleId)
                if (!allSentOk) {
                    val reason = smsErrorDescription(resultCode)
                    alarmGateway.cancelScheduleAlarms(scheduleId)
                    if (scheduleEngine.tryClaimForEvaluation(attemptId)) {
                        scheduleEngine.finishEvaluationAndAdvance(
                            attemptId = attemptId,
                            outcome = CallAttemptOutcome.FAILED_SMS,
                            endedAtMillis = now,
                            durationSeconds = null,
                            matchedCallLogId = null,
                            errorDetail = reason
                        )
                    }
                    if (schedule != null && !schedule.isTest) {
                        notifySmsResult(schedule, attempt.attemptNumber, false, reason)
                    }
                    return
                }

                val alreadyDelivered = delivChars.isNotEmpty() && delivChars.all { it == 'D' }
                val finalOutcome = if (alreadyDelivered) {
                    CallAttemptOutcome.SMS_DELIVERED
                } else {
                    CallAttemptOutcome.SMS_SENT
                }
                alarmGateway.cancelScheduleAlarms(scheduleId)
                if (scheduleEngine.tryClaimForEvaluation(attemptId)) {
                    scheduleEngine.finishEvaluationAndAdvance(
                        attemptId = attemptId,
                        outcome = finalOutcome,
                        endedAtMillis = now,
                        durationSeconds = null,
                        matchedCallLogId = null,
                        errorDetail = null
                    )
                }
                if (schedule != null && !schedule.isTest) {
                    notifySmsResult(
                        schedule,
                        attempt.attemptNumber,
                        true,
                        if (alreadyDelivered) "Delivered by carrier" else "Sent via carrier"
                    )
                }
            } else {
                delivChars[partIndex] = if (resultCode == Activity.RESULT_OK) 'D' else 'F'
                val newDelivState = String(delivChars)
                val newSentState = String(sentChars)
                val delivAt = now

                if (attempt.outcome == CallAttemptOutcome.SENDING) {
                    attemptDao.updateSmsPartStates(
                        attemptId = attemptId,
                        smsSentState = newSentState,
                        smsDeliveredState = newDelivState,
                        smsSentAtMillis = attempt.smsSentAtMillis,
                        smsDeliveredAtMillis = delivAt
                    )
                    return
                }

                // Already in SMS_SENT: update part states and upgrade atomically if all parts delivered
                if (delivChars.isNotEmpty() && delivChars.all { it == 'D' }) {
                    val upgraded = attemptDao.upgradeSmsToDelivered(
                        attemptId = attemptId,
                        smsDeliveredState = newDelivState,
                        smsDeliveredAtMillis = delivAt
                    )
                    if (upgraded == 1) {
                        scheduleEngine.logDiagnostic(
                            scheduleId = scheduleId,
                            attemptNumber = attempt.attemptNumber,
                            category = "SMS",
                            message = "Message #${attempt.attemptNumber} delivered to recipient"
                        )
                    }
                } else {
                    attemptDao.updateSmsPartStates(
                        attemptId = attemptId,
                        smsSentState = newSentState,
                        smsDeliveredState = newDelivState,
                        smsSentAtMillis = attempt.smsSentAtMillis,
                        smsDeliveredAtMillis = delivAt
                    )
                }
            }
        }
    }

    suspend fun onSmsTimeout(scheduleId: Long, attemptId: Long) {
        smsReceiptMutex.withLock {
            val attempt = attemptDao.getById(attemptId) ?: return
            if (attempt.scheduleId != scheduleId || attempt.outcome != CallAttemptOutcome.SENDING) return

            val now = clock.nowMillis()
            val sentChars = attempt.smsSentState.toCharArray()
            val delivChars = attempt.smsDeliveredState.toCharArray()
            val allSentOk = sentChars.isNotEmpty() && sentChars.all { it == 'S' }
            val allDelivered = delivChars.isNotEmpty() && delivChars.all { it == 'D' }

            val outcome = when {
                allSentOk && allDelivered -> CallAttemptOutcome.SMS_DELIVERED
                allSentOk -> CallAttemptOutcome.SMS_SENT
                else -> CallAttemptOutcome.FAILED_SMS
            }
            val detail = if (outcome == CallAttemptOutcome.FAILED_SMS) {
                "Carrier send confirmation timed out"
            } else {
                null
            }
            if (scheduleEngine.tryClaimForEvaluation(attemptId)) {
                scheduleEngine.finishEvaluationAndAdvance(
                    attemptId = attemptId,
                    outcome = outcome,
                    endedAtMillis = now,
                    durationSeconds = null,
                    matchedCallLogId = null,
                    errorDetail = detail
                )
            }
            val schedule = scheduleDao.getById(scheduleId)
            if (schedule != null && !schedule.isTest && outcome == CallAttemptOutcome.FAILED_SMS) {
                notifySmsResult(schedule, attempt.attemptNumber, false, detail)
            }
        }
    }

    companion object {
        const val SMS_RECEIPT_TIMEOUT_MILLIS = 30_000L

        fun smsErrorDescription(resultCode: Int): String = when (resultCode) {
            SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular signal"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio off or airplane mode"
            SmsManager.RESULT_ERROR_NULL_PDU -> "Carrier message format error"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Carrier SMS rate limit exceeded"
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Carrier blocked short-code SMS"
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Carrier failed to send message"
            else -> "Message send failed (carrier error $resultCode)"
        }
    }
}
