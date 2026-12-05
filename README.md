# ADialer

[![Android CI](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/sanjan-github/ADialer?label=Release)](https://github.com/sanjan-github/ADialer/releases/latest)
![Android API](https://img.shields.io/badge/API-26%E2%80%9337-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](./LICENSE)

**ADialer** is an offline-first native Android application built with **Kotlin, Jetpack Compose, and Material 3 Expressive**. Pick any contact or enter a phone number, set a start date and time, choose how many recurring calls (`N`) to place and at what interval (`Δt`), and let ADialer wake your phone and place real carrier phone calls on schedule—even when locked or in the background.

---

## Download & Install

Grab the latest signed APK directly from the **[GitHub Releases](https://github.com/sanjan-github/ADialer/releases/latest)** page:

1. Download **`ADialer-v1.0.0.apk`** on your Android phone (Android 8.0 / API 26 or newer).
2. Install the APK and open **ADialer**.
3. Tap **Fix** (**Device Readiness**) on the top bar and grant all **Required** items (`Phone`, `Read Phone State`, `Alarms & reminders`, `Notifications`).
4. Grant **Recommended** reliability items (`Full-Screen Alerts`, `Read Call Log`, `Unrestricted Battery Usage`, and `Display Over Other Apps` on Xiaomi/Oppo/Realme).
   - **Android 13–16 Sideload Tip:** If **Full-Screen Alerts** or **Display Over Other Apps** is greyed out after APK sideloading, tap **Open App Info** → top-right `⋮` menu → **Allow restricted settings**, then return and enable.

---

## Features

- **Flexible Contact & Recurring Scheduling:**
  - Pick contacts via system Contacts (`READ_CONTACTS`) or enter any number manually (emergency numbers are blocked for safety).
  - Material 3 `DatePicker` and `TimePicker`, repeat count (`N >= 1`), preset interval chips (`10s`, `30s`, `1m`, `5m`, `15m`, `1h`, `1d`) plus custom `sec`/`min`/`hr`/`day` intervals.
  - **1-Tap 10-Second Quick Test (`Test in 10s`):** Defaults to `N = 1` with an explicit real-call warning banner for fast device testing.
- **Hybrid Stop Rules:**
  - **Always call `N` times** for fixed-interval recurring schedules, or
  - **Stop early if answered** using post-call `CallLog.Calls.DURATION > 0` detection (deduplicated by `Calls._ID`) plus instant manual **Stop**.
- **Lockscreen Wake & 3-Second Cancel Shield:**
  - Uses `AlarmManager.setAlarmClock()` with API 34–36+ creator Background Activity Launch (BAL) opt-in paired with an external `+2s` `DispatchWatchdogReceiver` full-screen alert fallback.
  - Wakes over the lockscreen into a resize-safe **3-second Cancel Shield** (with pre-call alert chime/vibration, or an optional `0s` instant mode) before dialing—preventing accidental calls.
  - Automatically defers busy/active calls cleanly up to `5` retries.
- **Dual-SIM & Audio Controls:**
  - Per-schedule **`SIM 1` / `SIM 2` / `System Default`** selector backed by `PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION` subscription matching.
  - Optional best-effort **Auto-Speakerphone** toggle.
- **Live Shade Controls & Diagnostics:**
  - Persistent countdown notification with trampoline-free **Call Now**, **Skip Next**, and **Stop Sequence** buttons.
  - Foreground `specialUse` `CallMonitorService` (`15s` `OFFHOOK` watchdog) + `PHONE_STATE` fallback + automatic reschedule recovery across reboots and clock/timezone changes.
  - 2-tab **Execution & Diagnostic Logs** with phone-number-masked **Copy Diagnostics**.

---

## Permissions & Privacy

ADialer is **100% offline** (`allowBackup="false"`, zero `INTERNET` permission, zero analytics, zero cloud SDKs).

| Category | Permissions | Purpose |
|---|---|---|
| **Required** | `CALL_PHONE`, `READ_PHONE_STATE`, `SCHEDULE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `MODIFY_AUDIO_SETTINGS`, `VIBRATE` | Exact wakeups, call placement, Dual-SIM detection, call state tracking, pre-call cue, reboot recovery |
| **Optional** | `READ_CONTACTS`, `READ_CALL_LOG`, `USE_FULL_SCREEN_INTENT`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW` | Contact picker, *Stop if answered* log matching, lockscreen wakeups, OEM battery resilience |

---

## Project Architecture

```text
app/src/main/java/com/adialer/app/
├── domain/      # Pure-Kotlin scheduling state machine, interval math, phone validator, CallLog matcher
├── data/        # Room 2.8.5 database, entities, DAOs, type converters, exported schemas
├── scheduler/   # AlarmScheduler, PendingIntentFactory, ScheduleEngine, Watchdog, Boot & Shade receivers
├── telephony/   # CallPlacer (Dual-SIM), CallMonitorService (specialUse FGS), CallLogHelper, Speakerphone
└── ui/          # Compose Material 3 Dynamic Color UI: Dashboard, Editor Sheet, Cancel Shield, Readiness, Logs
```

### Tech Stack

- **Kotlin:** `2.2.10` (AGP `9.4.1` built-in Kotlin) · **Gradle:** `9.6.0` · **KSP:** `2.3.15` · **JVM Target:** `17`
- **Android SDK:** `minSdk = 26` · `targetSdk = 36` · `compileSdk = 37`
- **UI:** Jetpack Compose BOM `2026.02.01`, Material 3 `1.4.0`, Navigation Compose `2.10.2`
- **Persistence:** Room `2.8.5` (atomic SQL transition locks)
- **Verification:** `24` deterministic JVM unit tests + `ADialerDatabaseTest` Room instrumentation test (verified on physical **Samsung Galaxy M34 `SM-M346B`**, Android 17 / API 37)

---

## Building from Source

Requires **Android Studio `2026.2.1+`** (or Android SDK Platform `37`) and **JDK 17+**.

```bash
# Run JVM unit tests (24 tests)
./gradlew :app:testDebugUnitTest

# Run Room instrumentation tests on a connected Android device/emulator
./gradlew :app:connectedDebugAndroidTest

# Run Android Lint and build Debug / Release APKs
./gradlew :app:lintDebug :app:assembleDebug :app:assembleRelease
```

APK outputs:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release (debug-signed for local sideloading): `app/build/outputs/apk/release/app-release.apk`

---

## Roadmap

Planned ideas for future releases:
- Optional Default Phone / Dialer role (`ROLE_DIALER` + `InCallService`) for real-time answered vs. voicemail detection and configurable ring timeout.
- Calendar day-of-week recurrence rules (e.g., Mon/Wed/Fri schedules).
- Jetpack Glance home-screen countdown & panic-stop widget.
- Reusable schedule templates and local JSON/CSV import/export.

---

## Security & License

- **Security:** See [SECURITY.md](./SECURITY.md) for privacy guarantees and vulnerability reporting.
- **License:** Licensed under the [Apache License 2.0](./LICENSE).
