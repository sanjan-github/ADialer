package com.adialer.app.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

data class SimSlotInfo(
    val slotIndex: Int,
    val subscriptionId: Int,
    val displayName: String,
    val carrierName: String
)

sealed interface SimResolution {
    data object UseDefault : SimResolution
    data class Resolved(val handle: PhoneAccountHandle) : SimResolution
    data class BoundSimUnavailable(val reason: String) : SimResolution
}

sealed interface PlaceCallResult {
    data class Placed(val usedFallbackIntent: Boolean) : PlaceCallResult
    data class PermissionDenied(val permission: String) : PlaceCallResult
    data class Failed(val reason: String) : PlaceCallResult
}

/**
 * Places cellular calls via TelecomManager with strict SIM subscription binding
 * (never blind slot array indexing) and safe permission guards.
 */
class CallPlacer(private val context: Context) {

    private val telecomManager: TelecomManager?
        get() = context.getSystemService(TelecomManager::class.java)

    private val telephonyManager: TelephonyManager?
        get() = context.getSystemService(TelephonyManager::class.java)

    private val subscriptionManager: SubscriptionManager?
        get() = context.getSystemService(SubscriptionManager::class.java)

    fun hasCallPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun getAvailableSims(): List<SimSlotInfo> {
        if (!hasReadPhoneStatePermission()) return emptyList()
        val sm = subscriptionManager ?: return emptyList()
        return try {
            sm.activeSubscriptionInfoList.orEmpty().map { info ->
                SimSlotInfo(
                    slotIndex = info.simSlotIndex,
                    subscriptionId = info.subscriptionId,
                    displayName = info.displayName?.toString()?.ifBlank { "SIM ${info.simSlotIndex + 1}" }
                        ?: "SIM ${info.simSlotIndex + 1}",
                    carrierName = info.carrierName?.toString().orEmpty()
                )
            }.sortedBy { it.slotIndex }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun isLineBusy(): Boolean {
        if (!hasReadPhoneStatePermission()) return false
        return try {
            telecomManager?.isInCall == true
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun resolveSimAccount(simSlotIndex: Int?, subscriptionId: Int?): SimResolution {
        if (simSlotIndex == null && subscriptionId == null) {
            return SimResolution.UseDefault
        }
        if (!hasReadPhoneStatePermission()) {
            return SimResolution.BoundSimUnavailable("Phone status permission missing for SIM selection")
        }
        val tm = telecomManager
            ?: return SimResolution.BoundSimUnavailable("TelecomManager unavailable")
        val sm = subscriptionManager
            ?: return SimResolution.BoundSimUnavailable("SubscriptionManager unavailable")

        val activeSubs = try {
            sm.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            return SimResolution.BoundSimUnavailable("Phone status permission denied while querying SIMs")
        }

        val targetSub: SubscriptionInfo = when {
            subscriptionId != null -> activeSubs.firstOrNull { it.subscriptionId == subscriptionId }
            simSlotIndex != null -> activeSubs.firstOrNull { it.simSlotIndex == simSlotIndex }
            else -> null
        } ?: return SimResolution.BoundSimUnavailable("Selected SIM is disabled or removed")

        val simAccounts = try {
            tm.callCapablePhoneAccounts.filter { handle ->
                tm.getPhoneAccount(handle)?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
            }
        } catch (_: SecurityException) {
            return SimResolution.BoundSimUnavailable("Cannot read call-capable SIM accounts")
        }

        val matched = matchHandleToSubscription(simAccounts, targetSub)
            ?: return SimResolution.BoundSimUnavailable(
                "No Telecom handle found for ${targetSub.displayName ?: "SIM ${targetSub.simSlotIndex + 1}"}"
            )

        return SimResolution.Resolved(matched)
    }

    private fun matchHandleToSubscription(
        simAccounts: List<PhoneAccountHandle>,
        target: SubscriptionInfo
    ): PhoneAccountHandle? {
        val telMgr = telephonyManager
        val targetSubId = target.subscriptionId

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && telMgr != null) {
            for (handle in simAccounts) {
                val handleSubId = try {
                    telMgr.getSubscriptionId(handle)
                } catch (_: SecurityException) {
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                }
                if (handleSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && handleSubId == targetSubId) {
                    return handle
                }
            }
        }

        val subIdStr = targetSubId.toString()
        @Suppress("DEPRECATION")
        val iccId = target.iccId?.takeIf { it.isNotBlank() }

        for (handle in simAccounts) {
            val id = handle.id
            if (id == subIdStr || id.contains(subIdStr)) {
                return handle
            }
            if (iccId != null && id.contains(iccId, ignoreCase = true)) {
                return handle
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    fun placeCall(
        normalizedNumber: String,
        simSlotIndex: Int?,
        subscriptionId: Int?,
        speakerphoneHint: Boolean
    ): PlaceCallResult {
        if (!hasCallPermission()) {
            return PlaceCallResult.PermissionDenied(Manifest.permission.CALL_PHONE)
        }

        val simResolution = resolveSimAccount(simSlotIndex, subscriptionId)
        val accountHandle = when (simResolution) {
            SimResolution.UseDefault -> null
            is SimResolution.Resolved -> simResolution.handle
            is SimResolution.BoundSimUnavailable -> return PlaceCallResult.Failed(simResolution.reason)
        }

        val tm = telecomManager ?: return PlaceCallResult.Failed("TelecomManager unavailable")
        val telUri = Uri.fromParts("tel", normalizedNumber, null)
        val extras = Bundle().apply {
            if (accountHandle != null) {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
            }
            if (speakerphoneHint) {
                putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
            }
        }

        return try {
            tm.placeCall(telUri, extras)
            PlaceCallResult.Placed(usedFallbackIntent = false)
        } catch (e: SecurityException) {
            PlaceCallResult.Failed("SecurityException placing call: ${e.message}")
        } catch (_: UnsupportedOperationException) {
            fallbackActionCall(telUri, accountHandle)
        } catch (_: IllegalStateException) {
            fallbackActionCall(telUri, accountHandle)
        }
    }

    private fun fallbackActionCall(
        telUri: Uri,
        accountHandle: PhoneAccountHandle?
    ): PlaceCallResult {
        val intent = Intent(Intent.ACTION_CALL, telUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (accountHandle != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
            }
        }
        return try {
            context.startActivity(intent)
            PlaceCallResult.Placed(usedFallbackIntent = true)
        } catch (e: SecurityException) {
            PlaceCallResult.Failed("Fallback ACTION_CALL SecurityException: ${e.message}")
        } catch (e: ActivityNotFoundException) {
            PlaceCallResult.Failed("No dialer activity available: ${e.message}")
        }
    }
}
