# ADialer

Offline-first native Android application (Kotlin + Jetpack Compose + Material 3 Expressive) that automatically places carrier phone calls on a predetermined schedule across `N` recurring attempts at configurable intervals.

## Core Capabilities (v1.0)
- **Contact & Schedule Setup:** Manual phone entry or Contacts Picker (`READ_CONTACTS`), M3 `DatePicker` / `TimePicker`, recurring call count (`N >= 1`), interval presets (`10s`, `30s`, `1m`, `5m`, `15m`, `1h`, `1d`) + custom `sec`/`min`/`hr`/`day`, and a 1-tap **Test in 10s** quick trigger (`N=1` default).
- **Hybrid Recurring Rule:** Choose **Always call N times** or **Stop if answered** (post-call `CallLog.Calls.DURATION > 0` check + instant manual Stop).
- **Modern Android Reliability (API 26–37):**
  - `AlarmManager.setAlarmClock()` with API 34–36+ creator BAL opt-in (`setPendingIntentCreatorBackgroundActivityStartMode`) + paired `+2s` `DispatchWatchdogReceiver` FSI fallback.
  - Lockscreen-capable `CallDispatchActivity` with resize-safe 3-second Cancel Shield, pre-call alert chime/vibration, capped busy-line deferrals, and Dual-SIM `PhoneAccountHandle` routing.
  - Foreground `specialUse` `CallMonitorService` (`15s` `OFFHOOK` watchdog) + manifest `PHONE_STATE` fallback sharing Room's atomic `DIALING -> EVALUATING` lock + `BOOT_COMPLETED` reboot recovery.
- **Device Readiness & On-Device Logs:** Built-in Readiness Checklist (Required vs Optional permissions, Android 13–16 sideload `"Allow restricted settings"` 3-dot walkthrough, OEM battery tips) and a 2-tab Execution & Diagnostic Log screen with masked `Copy Diagnostics`.

## Building in Android Studio or Terminal

- **Requirements:** Android Studio `2026.2.1+`, Android SDK Platform `37`, Java 17+ (`local.properties` points to your Android SDK).
- **Debug APK:** `./gradlew :app:assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK (debug-signed for sideload testing):** `./gradlew :app:assembleRelease` -> `app/build/outputs/apk/release/app-release.apk`
- **Run Tests & Lint:** `./gradlew :app:testDebugUnitTest :app:lintDebug`

## Phone Install & 10-Second Smoke Test Runbook
1. Install `app-debug.apk` onto your phone via Android Studio **Run** (`▶`) or `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. Open **ADialer** and tap **Fix** (Device Readiness). Grant all **Required** items:
   - `CALL_PHONE`, `READ_PHONE_STATE`, `Alarms & reminders`, `Notifications`.
3. Grant **Recommended** safeguards (`Full-Screen Alerts`, `Read Call Log`, `Unrestricted Battery Usage`, and `Display Over Other Apps` if on Xiaomi/Oppo/Realme).
   - *Android 13–16 Sideload Tip:* If **Full-Screen Alerts** or **Display Over Other Apps** is greyed out, tap **Open App Info** -> top-right `⋮` menu -> **Allow restricted settings**, then return and enable.
4. Return to Dashboard, tap **Test 10s**, enter a secondary phone/voicemail/test number, and tap **Arm 10s Test**.
5. Lock your phone screen immediately. After 10 seconds, verify the screen wakes, plays the alert cue, shows the 3-second Cancel Shield, dials automatically, and records the attempt under **Execution Logs**.
