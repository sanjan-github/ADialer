package com.adialer.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

enum class CheckActionKind {
    RUNTIME_PERMISSION,
    EXACT_ALARM_SETTINGS,
    FULL_SCREEN_INTENT_SETTINGS,
    BATTERY_OPTIMIZATION_SETTINGS,
    OVERLAY_SETTINGS
}

data class ReadinessCheckItem(
    val id: String,
    val title: String,
    val description: String,
    val isRequired: Boolean,
    val isGranted: Boolean,
    val runtimePermission: String? = null,
    val actionKind: CheckActionKind
)

data class DeviceReadinessSnapshot(
    val items: List<ReadinessCheckItem>,
    val manufacturerName: String,
    val oemGuidanceTitle: String,
    val oemGuidanceSteps: List<String>,
    val needsRestrictedSettingsHint: Boolean
) {
    val requiredCount: Int get() = items.count { it.isRequired }
    val requiredGrantedCount: Int get() = items.count { it.isRequired && it.isGranted }
    val allRequiredReady: Boolean get() = items.filter { it.isRequired }.all { it.isGranted }
    val allRecommendedReady: Boolean get() = items.all { it.isGranted }
}

/**
 * Inspects live runtime permissions and special system accesses with explicit SDK_INT gates,
 * plus safe Settings launchers that fall back to App Info when OEM activities are missing.
 */
object ReadinessHelper {

    fun inspect(context: Context): DeviceReadinessSnapshot {
        val items = mutableListOf<ReadinessCheckItem>()

        items += ReadinessCheckItem(
            id = "call_phone",
            title = "Make Phone Calls (CALL_PHONE)",
            description = "Required to automatically place scheduled cellular calls.",
            isRequired = true,
            isGranted = hasPermission(context, Manifest.permission.CALL_PHONE),
            runtimePermission = Manifest.permission.CALL_PHONE,
            actionKind = CheckActionKind.RUNTIME_PERMISSION
        )

        items += ReadinessCheckItem(
            id = "read_phone_state",
            title = "Phone State & SIM Info",
            description = "Required to detect busy lines, SIM slots, and when calls finish.",
            isRequired = true,
            isGranted = hasPermission(context, Manifest.permission.READ_PHONE_STATE),
            runtimePermission = Manifest.permission.READ_PHONE_STATE,
            actionKind = CheckActionKind.RUNTIME_PERMISSION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(AlarmManager::class.java)
            val exactGranted = am?.canScheduleExactAlarms() == true
            items += ReadinessCheckItem(
                id = "exact_alarm",
                title = "Alarms & Reminders",
                description = "Required on Android 12+ so calls wake the phone on exact schedule.",
                isRequired = true,
                isGranted = exactGranted,
                actionKind = CheckActionKind.EXACT_ALARM_SETTINGS
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            items += ReadinessCheckItem(
                id = "post_notifications",
                title = "Notifications",
                description = "Required on Android 13+ for countdown controls and call monitor status.",
                isRequired = true,
                isGranted = hasPermission(context, Manifest.permission.POST_NOTIFICATIONS),
                runtimePermission = Manifest.permission.POST_NOTIFICATIONS,
                actionKind = CheckActionKind.RUNTIME_PERMISSION
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val fsiGranted = nm?.canUseFullScreenIntent() == true
            items += ReadinessCheckItem(
                id = "full_screen_intent",
                title = "Full-Screen Alerts (Lockscreen)",
                description = "Recommended on Android 14+ so the 3s Cancel Shield pops over lockscreen.",
                isRequired = false,
                isGranted = fsiGranted,
                actionKind = CheckActionKind.FULL_SCREEN_INTENT_SETTINGS
            )
        }

        items += ReadinessCheckItem(
            id = "send_sms",
            title = "Send SMS Messages (SEND_SMS)",
            description = "Optional permission required only when scheduling carrier SMS messages.",
            isRequired = false,
            isGranted = hasPermission(context, Manifest.permission.SEND_SMS),
            runtimePermission = Manifest.permission.SEND_SMS,
            actionKind = CheckActionKind.RUNTIME_PERMISSION
        )

        items += ReadinessCheckItem(
            id = "read_call_log",
            title = "Read Call Log",
            description = "Recommended for 'Stop early if answered' post-call duration detection.",
            isRequired = false,
            isGranted = hasPermission(context, Manifest.permission.READ_CALL_LOG),
            runtimePermission = Manifest.permission.READ_CALL_LOG,
            actionKind = CheckActionKind.RUNTIME_PERMISSION
        )

        items += ReadinessCheckItem(
            id = "read_contacts",
            title = "Read Contacts",
            description = "Optional permission used only when picking contacts from your address book.",
            isRequired = false,
            isGranted = hasPermission(context, Manifest.permission.READ_CONTACTS),
            runtimePermission = Manifest.permission.READ_CONTACTS,
            actionKind = CheckActionKind.RUNTIME_PERMISSION
        )

        val pm = context.getSystemService(PowerManager::class.java)
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        items += ReadinessCheckItem(
            id = "battery_unrestricted",
            title = "Unrestricted Battery Usage",
            description = "Prevents Doze or OEM task killers from delaying scheduled calls.",
            isRequired = false,
            isGranted = batteryUnrestricted,
            actionKind = CheckActionKind.BATTERY_OPTIMIZATION_SETTINGS
        )

        items += ReadinessCheckItem(
            id = "overlay",
            title = "Display Over Other Apps",
            description = "Optional boost for Xiaomi, Oppo, and Realme background call wakeups.",
            isRequired = false,
            isGranted = Settings.canDrawOverlays(context),
            actionKind = CheckActionKind.OVERLAY_SETTINGS
        )

        val manufacturer = Build.MANUFACTURER.orEmpty()
        val (oemTitle, oemSteps) = oemGuidance(manufacturer)

        return DeviceReadinessSnapshot(
            items = items,
            manufacturerName = manufacturer.ifBlank { "Android" },
            oemGuidanceTitle = oemTitle,
            oemGuidanceSteps = oemSteps,
            needsRestrictedSettingsHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    }

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("BatteryLife")
    fun openSettingsFor(context: Context, actionKind: CheckActionKind) {
        val pkgUri = "package:${context.packageName}".toUri()
        val intent = when (actionKind) {
            CheckActionKind.RUNTIME_PERMISSION -> appDetailsIntent(pkgUri)
            CheckActionKind.EXACT_ALARM_SETTINGS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
                } else {
                    appDetailsIntent(pkgUri)
                }
            }
            CheckActionKind.FULL_SCREEN_INTENT_SETTINGS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri)
                } else {
                    appDetailsIntent(pkgUri)
                }
            }
            CheckActionKind.BATTERY_OPTIMIZATION_SETTINGS -> {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
            }
            CheckActionKind.OVERLAY_SETTINGS -> {
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsSettings(context)
        } catch (_: SecurityException) {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = appDetailsIntent("package:${context.packageName}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun shouldGuideToRestrictedSettings(context: Context, permission: String): Boolean {
        if (hasPermission(context, permission)) return false
        val activity = context.findActivity() ?: return true
        return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    private fun appDetailsIntent(pkgUri: Uri): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)

    private fun oemGuidance(manufacturer: String): Pair<String, List<String>> {
        val m = manufacturer.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                "Xiaomi / HyperOS / MIUI Tips" to listOf(
                    "Enable Autostart in App Info -> Permissions -> Autostart.",
                    "Set Battery Saver to 'No restrictions'.",
                    "Enable 'Display pop-up windows while running in the background' + 'Show on Lock screen'."
                )
            m.contains("samsung") ->
                "Samsung One UI Tips" to listOf(
                    "Open App Info -> Battery -> select 'Unrestricted'.",
                    "Ensure ADialer is NOT in Background usage limits -> Sleeping / Deep sleeping apps."
                )
            m.contains("oneplus") || m.contains("oppo") || m.contains("realme") ->
                "OnePlus / ColorOS / Realme Tips" to listOf(
                    "Open App Info -> Battery usage -> enable 'Allow background activity' and 'Allow auto launch'.",
                    "Lock ADialer in Recents if aggressive RAM killer closes schedules."
                )
            else ->
                "$manufacturer Background Reliability Tips" to listOf(
                    "Keep Alarms & reminders and Battery Unrestricted enabled.",
                    "Enable Developer Mode in Settings to test your device wakeup flow with a 10s quick run."
                )
        }
    }
}
