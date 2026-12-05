# ADialer

[![Android CI](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml)
![Android API](https://img.shields.io/badge/API-26%E2%80%9337-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.02.01-4285F4?logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](./LICENSE)

Offline-first native Android application (**Kotlin + Jetpack Compose + Material 3 Expressive**) that schedules recurring carrier phone calls (`N` attempts at configurable intervals `Δt`), reliably wakes the phone across modern Android lockscreens (`API 26–37`), guards against accidental pocket dials with a **3-second Cancel Shield**, and places carrier calls automatically.

---

## Core Capabilities (v1.0)

- **Contact & Schedule Setup:** Pick from device Contacts (`READ_CONTACTS`) or enter numbers manually; set start date/time via Material 3 `DatePicker`/`TimePicker`, repeat count (`N >= 1`), interval presets (`10s`, `30s`, `1m`, `5m`, `15m`, `1h`, `1d`) or custom `sec`/`min`/`hr`/`day`, plus a 1-tap **Test in 10s** (`N=1` default) quick trigger.
- **Hybrid Recurring Policy:** Choose **Always call N times** or **Stop if answered** (`CallLog.Calls.DURATION > 0` check via `Calls._ID`-deduplicated polling + instant manual Stop).
- **Android 14–17 Wake & Lockscreen Delivery:**
  - `AlarmManager.setAlarmClock()` with API 34–36+ creator Background Activity Launch (BAL) opt-in (`setPendingIntentCreatorBackgroundActivityStartMode`) paired with an external `+2s` `DispatchWatchdogReceiver` full-screen intent backup.
  - Lockscreen-capable `CallDispatchActivity` featuring a resize-safe 3-second Cancel Shield (plus optional `0s` instant mode), pre-call alert chime/vibration, capped busy-line deferrals (`MAX_BUSY_DEFERRALS = 5`), and Dual-SIM `PhoneAccountHandle` routing (`SIM 1`, `SIM 2`, or `System Default`).
  - Foreground `specialUse` `CallMonitorService` (`15s` `OFFHOOK` watchdog) + `PhoneStateFallbackReceiver` sharing Room's atomic `DIALING -> EVALUATING` transition lock, plus `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, and exact-alarm grant recovery.
- **Live Shade Controls & Readiness Diagnostics:**
  - Persistent countdown notification with trampoline-free **Call Now**, **Skip Next**, and **Stop Sequence** controls.
  - Built-in **Device Readiness** screen (Required vs. Recommended checks, OEM battery guidance, and Android 13–16 sideload `"Allow restricted settings"` 3-dot walkthrough) and a 2-tab **Execution & Diagnostic Log** screen with masked **Copy Diagnostics**.

---

## Architecture & Module Map

```text
app/src/main/java/com/adialer/app/
├── domain/      # Pure-Kotlin state machine, interval math, phone validation, CallLog matching, Clock
├── data/        # Room 2.8.5 entities, DAOs, type converters, exported schema (schemas/1.json)
├── scheduler/   # AlarmScheduler, PendingIntentFactory, ScheduleEngine, Watchdog, Boot & Shade receivers
├── telephony/   # CallPlacer (Dual-SIM), CallMonitorService (specialUse FGS), CallLogHelper, Speakerphone
└── ui/          # Compose M3 Expressive UI: SchedulesScreen, ScheduleEditorSheet, CallDispatchActivity, Readiness, Logs
```

- [`domain/`](app/src/main/java/com/adialer/app/domain): Zero Android dependencies (`ScheduleStateMachine`, `IntervalPolicy`, `PhoneValidator`, `CallLogMatcher`).
- [`data/`](app/src/main/java/com/adialer/app/data): `ADialerDatabase` (`Room 2.8.5`, exported schema [`1.json`](app/schemas/com.adialer.app.data.ADialerDatabase/1.json)) with atomic `claimForDialing` / `claimForEvaluation` SQL guards.
- [`scheduler/`](app/src/main/java/com/adialer/app/scheduler): `AlarmScheduler`, `ScheduleEngine`, `NotificationHelper` (4 channels & partitioned notification IDs), `DispatchWatchdogReceiver`, `BootAndPackageReceiver`, `ShadeActionReceiver`.
- [`telephony/`](app/src/main/java/com/adialer/app/telephony): `CallPlacer`, `CallMonitorService`, `CallLogHelper`, `SpeakerphoneController`, `PhoneStateFallbackReceiver`.
- [`ui/`](app/src/main/java/com/adialer/app/ui): Dynamic Color M3 theme (`Theme.kt`), `MainActivity`, `SchedulesScreen`, `ScheduleEditorSheet`, `CallDispatchActivity`, `ReadinessScreen`, `ExecutionLogScreen`.

---

## Tech Stack

| Layer | Version / Details |
|-------|-------------------|
| **Language / Kotlin** | Kotlin `2.2.10` (AGP `9.4.1` built-in Kotlin) |
| **Build System** | Gradle `9.6.0`, KSP `2.3.15`, `JvmTarget.JVM_17` |
| **SDK Targets** | `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37` |
| **UI** | Jetpack Compose BOM `2026.02.01`, Material 3 `1.4.0`, Navigation Compose `2.10.2` |
| **Persistence** | Room `2.8.5` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`) |
| **Testing** | JUnit `4.13.2`, `kotlinx-coroutines-test`, AndroidX Test (`core-ktx`, `ext:junit`, `runner`) |

---

## Permissions & Privacy

ADialer is **100% offline** (`allowBackup="false"`, zero analytics, zero ad SDKs, zero network permissions). Diagnostic exports automatically mask phone numbers.

- **Required:** `CALL_PHONE`, `READ_PHONE_STATE`, `SCHEDULE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `MODIFY_AUDIO_SETTINGS`, `VIBRATE`.
- **Optional / Enhanced Reliability:** `READ_CONTACTS` (contact picker), `READ_CALL_LOG` (post-call answered check for *Stop if answered*), `USE_FULL_SCREEN_INTENT`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW`.
- **Safety:** Emergency numbers (`PhoneNumberUtils.isEmergencyNumber`) are rejected before scheduling or dialing.

---

## Building & Running Tests

- **Requirements:** Android Studio `2026.2.1+` (or Android SDK Platform `37`) and **JDK 17+** (on Windows, ensure `JAVA_HOME` points to JDK 17+ such as Android Studio's JBR rather than JDK 8).

```bash
# Unit tests (24 deterministic JVM tests)
./gradlew :app:testDebugUnitTest

# Room instrumentation tests (requires connected device/emulator)
./gradlew :app:connectedDebugAndroidTest

# Android Lint & Debug/Release APKs (release is debug-signed for personal sideloading)
./gradlew :app:lintDebug :app:assembleDebug :app:assembleRelease
```

APK outputs:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

Verified on host (`24/24` JVM unit tests passing, `lintDebug` `0` errors) and physical hardware (**Samsung Galaxy M34 `SM-M346B`, Android 17 / API 37** — `ADialerDatabaseTest` `1/1` passing and `MainActivity` live UI verified).

---

## Phone Install & 10-Second Smoke Test Runbook

1. Install `app-debug.apk` onto your phone via Android Studio **Run** (`▶`) or:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. Open **ADialer** and tap **Fix** (**Device Readiness**). Grant all **Required** items (`CALL_PHONE`, `READ_PHONE_STATE`, `Alarms & reminders`, `Notifications`).
3. Grant **Recommended** safeguards (`Full-Screen Alerts`, `Read Call Log`, `Unrestricted Battery Usage`, and `Display Over Other Apps` on Xiaomi/Oppo/Realme).
   - *Android 13–16 Sideload Tip:* If **Full-Screen Alerts** or **Display Over Other Apps** is greyed out after APK sideloading, tap **Open App Info** -> top-right `⋮` menu -> **Allow restricted settings**, then return and enable.
4. Return to the dashboard, tap **Test 10s**, enter a secondary phone or test number, and tap **Arm 10s Test**.
5. Lock your phone screen immediately. After 10 seconds, verify the screen wakes, plays the alert cue, shows the 3-second Cancel Shield, dials automatically, and records the attempt under **Execution Logs**.

---

## Roadmap, Security & License

- Planned v2 backlog items (`ROLE_DIALER` + `InCallService`, weekday rules, Glance widget, CSV/JSON presets): see [TODOS.md](./TODOS.md).
- Security model & private vulnerability reporting: see [SECURITY.md](./SECURITY.md).
- Licensed under the [Apache License 2.0](./LICENSE).
