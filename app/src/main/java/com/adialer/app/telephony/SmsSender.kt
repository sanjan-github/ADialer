package com.adialer.app.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.adialer.app.domain.EmergencyNumberChecker
import com.adialer.app.scheduler.PendingIntentFactory

sealed interface SmsSendDispatchResult {
    data class Dispatched(val partCount: Int, val subscriptionIdUsed: Int?) : SmsSendDispatchResult
    data class PermissionMissing(val detail: String) : SmsSendDispatchResult
    data class Failure(val reason: String, val isPermanent: Boolean = false) : SmsSendDispatchResult
}

interface SmsGateway {
    fun sendSms(
        scheduleId: Long,
        attemptId: Long,
        phoneNumber: String,
        messageBody: String,
        subscriptionId: Int?
    ): SmsSendDispatchResult
}

class AndroidSmsSender(
    private val context: Context,
    private val emergencyNumberChecker: EmergencyNumberChecker,
    private val receiptReceiverClass: Class<*>
) : SmsGateway {

    private val subscriptionManager: SubscriptionManager?
        get() = context.getSystemService(SubscriptionManager::class.java)

    fun hasSendSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun sendSms(
        scheduleId: Long,
        attemptId: Long,
        phoneNumber: String,
        messageBody: String,
        subscriptionId: Int?
    ): SmsSendDispatchResult {
        if (!hasSendSmsPermission()) {
            return SmsSendDispatchResult.PermissionMissing("Send SMS permission is required")
        }
        if (messageBody.isBlank()) {
            return SmsSendDispatchResult.Failure("Message text cannot be empty", isPermanent = true)
        }
        if (emergencyNumberChecker.isEmergencyNumber(phoneNumber)) {
            return SmsSendDispatchResult.Failure("Emergency numbers cannot be scheduled", isPermanent = true)
        }

        val resolvedSubId = resolveSubscriptionId(subscriptionId)
            ?: if (subscriptionId != null && hasReadPhoneStatePermission()) {
                return SmsSendDispatchResult.Failure("Selected SIM card is currently unavailable")
            } else {
                subscriptionId
            }

        return try {
            val smsManager = resolveSmsManager(resolvedSubId)
            val divided = smsManager.divideMessage(messageBody)
            val parts = if (divided.isNullOrEmpty()) arrayListOf(messageBody) else divided
            val partCount = parts.size.coerceAtLeast(1)

            val sentIntents = ArrayList<android.app.PendingIntent>(partCount)
            val deliveryIntents = ArrayList<android.app.PendingIntent>(partCount)
            for (partIdx in 0 until partCount) {
                sentIntents += PendingIntentFactory.createSmsSentPendingIntent(
                    context = context,
                    receiverClass = receiptReceiverClass,
                    scheduleId = scheduleId,
                    attemptId = attemptId,
                    partIndex = partIdx,
                    partCount = partCount
                )
                deliveryIntents += PendingIntentFactory.createSmsDeliveryPendingIntent(
                    context = context,
                    receiverClass = receiptReceiverClass,
                    scheduleId = scheduleId,
                    attemptId = attemptId,
                    partIndex = partIdx,
                    partCount = partCount
                )
            }

            if (partCount <= 1) {
                smsManager.sendTextMessage(
                    phoneNumber,
                    null,
                    parts.first(),
                    sentIntents.first(),
                    deliveryIntents.first()
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    phoneNumber,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            }
            SmsSendDispatchResult.Dispatched(partCount = partCount, subscriptionIdUsed = resolvedSubId)
        } catch (se: SecurityException) {
            SmsSendDispatchResult.PermissionMissing(
                se.message ?: "Send SMS permission denied by system"
            )
        } catch (ex: Exception) {
            SmsSendDispatchResult.Failure(
                ex.message ?: "Failed to queue SMS with carrier"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveSubscriptionId(requestedSubId: Int?): Int? {
        if (requestedSubId != null) {
            if (!hasReadPhoneStatePermission()) return requestedSubId
            val active = try {
                subscriptionManager?.activeSubscriptionInfoList.orEmpty()
            } catch (_: SecurityException) {
                return requestedSubId
            }
            return requestedSubId.takeIf { id -> active.any { it.subscriptionId == id } }
        }

        val defaultSmsSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (defaultSmsSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return defaultSmsSubId
        }

        if (hasReadPhoneStatePermission()) {
            val firstActive = try {
                subscriptionManager?.activeSubscriptionInfoList?.firstOrNull()?.subscriptionId
            } catch (_: SecurityException) {
                null
            }
            if (firstActive != null && firstActive != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return firstActive
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(subscriptionId: Int?): SmsManager {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val root = context.getSystemService(SmsManager::class.java)
            if (root != null) {
                return if (subscriptionId != null && subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    root.createForSubscriptionId(subscriptionId)
                } else {
                    root
                }
            }
        }
        return if (subscriptionId != null && subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        } else {
            SmsManager.getDefault()
        }
    }
}
