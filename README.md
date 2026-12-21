# ADialer

[![Android CI](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sanjan-github/ADialer/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/sanjan-github/ADialer?label=Release)](https://github.com/sanjan-github/ADialer/releases/latest)
![Android API](https://img.shields.io/badge/API-26%E2%80%9337-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](./LICENSE)

**ADialer (v2.0.0)** is an offline-first native Android application built with **Kotlin, Jetpack Compose, and Material 3** for scheduled carrier **phone calls** and **SMS messages**. Pick a contact or phone number, set your start time or quick offset (`+1m`, `+5m`, `+15m`, `+1h`), choose repeat count (`N`) and cadence (`Δt`), select `SIM 1` / `SIM 2` / `System Default`, and let ADialer execute reliably—even when locked or in the background.

---

## Download & Install

Grab the latest APK directly from **[GitHub Releases](https://github.com/sanjan-github/ADialer/releases/latest)** or build locally:

1. Install **`ADialer`** on Android 8.0 (API 26) or newer.
2. Tap **Fix** (**Device Readiness**) in the top bar and grant required items for scheduled calls (`Make Phone Calls`, `Phone State & SIM Info`, `Alarms & reminders`, `Notifications`).
3. Optionally grant **Send SMS Messages (`SEND_SMS`)** if scheduling automated text messages, plus **Read Call Log**, **Full-Screen Alerts**, **Unrestricted Battery Usage**, and **Display Over Other Apps**.
   - **Android 13–17 Sideload Tip:** If `Send SMS Messages`, `Full-Screen Alerts`, or `Display Over Other Apps` is blocked or greyed out after sideloading, tap **Open App Info** → top-right `⋮` menu → **Allow restricted settings**, then return and enable.

---

## What's New in v2.0

- **Settings Screen & Theme Engine:**
  - **System / Light / Dark** modes, **Pure Black (`#000000`) AMOLED** surfaces with subtle `#2C2C2E` hairlines, and **Material You Dynamic Color** (Android 12+).
  - Synchronized window background & `UiModeManager` application night mode so cold startups have zero light-mode flash.
  - Persistent **Task Defaults** (`0s` / `3s` / `5s` Cancel Shield, pre-call chime, auto-speakerphone, default SIM, repeat count, interval cadence, and stop-if-answered) plus saved **SMS Snippets** CRUD.
- **Offline Dual-SIM SMS Scheduling (`SmsManager`):**
  - Unified **Call | Message** editor with GSM-7 (including extension characters) / Unicode live segment counter, custom + built-in message snippets, inline `SEND_SMS` readiness guard, and silent background dispatch (`SmsDispatchReceiver`) with live ongoing **Send Now / Skip Next / Stop** shade controls.
  - Atomic idempotent multipart `SMS_SENT` / `SMS_DELIVERED` carrier receipt tracking (`SmsDispatchCoordinator`) with `+30s` fallback timeout.
- **1-Tap Repeat Flows:**
  - Unfiltered homepage **Repeat Last** banner and per-card **Repeat** button across active and completed history cards, pre-filling the editor as a fresh schedule.
- **Descending History & Clean Consumer Activity Logs:**
  - Dashboard active/waiting tasks sort soonest-next-trigger ascending while completed/cancelled history sorts **descending** (newest first).
  - Human-readable labels throughout **Activity Logs** and error messages (no raw underscore enum constants).
  - **Developer Mode** switch in Settings (off by default) keeps normal UI free of `Test 10s` buttons, quick-test logs, diagnostic traces, and diagnostic export controls until explicitly needed.

---

## Screenshots

| Home (Pure Black AMOLED) | Home (Light) | Schedule Message Editor |
| :---: | :---: | :---: |
| <img src="./docs/screenshots/home-amoled.png" width="250" alt="Home screen in Pure Black AMOLED mode" /> | <img src="./docs/screenshots/home-light.png" width="250" alt="Home screen in Light mode" /> | <img src="./docs/screenshots/editor-message.png" width="250" alt="Unified Call and Message editor sheet" /> |

| Settings & Task Defaults | Activity Logs |
| :---: | :---: |
| <img src="./docs/screenshots/settings-amoled.png" width="250" alt="Settings screen with AMOLED toggle" /> | <img src="./docs/screenshots/activity-logs.png" width="250" alt="Clean Activity Logs screen" /> |

---

## Features & Safeguards

- **Hybrid Call Rules:** **Always call `N` times** or **Stop early if answered** via post-call `CallLog` duration detection, plus automatic busy-line deferral retries (up to `5` deferrals).
- **Lockscreen Wake & Cancel Shield:** `AlarmManager.setAlarmClock()` with API 34–36+ BAL opt-in, `+2s` `DispatchWatchdogReceiver`, and configurable `0s` / `3s` / `5s` Cancel Shield for calls.
- **Crash, Reboot & Upgrade Safe:** Room `2.8.5` v1→v2 non-destructive migration (`MIGRATION_1_2`) + `BootAndPackageReceiver` automatic schedule recovery.
- **100% Offline Privacy:** `allowBackup="false"`, zero `INTERNET` permission, masked phone numbers and redacted SMS bodies in diagnostics and lockscreen notifications.

---

## Zero Data Collection — Why?

**ADialer does not collect, track, upload, or share any of your data.** Everything—your contacts, phone numbers, scheduled messages, and activity logs—stays strictly on your phone.

- **No Internet Permission:** ADialer literally cannot connect to the internet (`android.permission.INTERNET` is not in the app). Even if it wanted to, Android blocks it from sending data anywhere.
- **No Servers, Accounts, or Analytics:** There are no logins, no cloud sync, no ads, and no crash/usage trackers.
- **No Cloud Backups:** Android cloud backup is disabled (`allowBackup="false"`) so your call and message schedules never leave your device.
- **Why?** A call and SMS scheduler handles your personal contacts and private messages—you shouldn't have to trust a third-party server with them.

---

## Project Architecture

```text
app/src/main/java/com/adialer/app/
├── domain/      # Schedule state machine, interval math, phone validator, GSM-7 segment calculator, display formatters
├── data/        # Room 2.8.5 v2 database (MIGRATION_1_2), entities, DAOs, AppSettingsRepository, exported schemas (1.json, 2.json)
├── scheduler/   # AlarmScheduler, PendingIntentFactory, ScheduleEngine, SmsDispatchCoordinator, Watchdog, Boot & Shade receivers
├── telephony/   # CallPlacer (Dual-SIM), AndroidSmsSender, SmsReceiptReceiver, CallMonitorService (FGS), CallLogHelper
└── ui/          # Compose Material 3 & AMOLED UI: Dashboard (Repeat Last), Unified Editor Sheet, Settings, Cancel Shield, Readiness, Activity Logs
```

### Verification

- **Unit Tests:** `36` deterministic JVM unit tests across `10` test suites (`:app:testDebugUnitTest`).
- **Instrumentation Tests:** `4` Room migration (`1 -> 2` via `MigrationTestHelper`) and DAO instrumentation tests verified on physical **Samsung Galaxy M34 `SM-M346B` (Android 17 / API 37)** (`:app:connectedDebugAndroidTest`).
- **Build & Static Analysis:** Verified `:app:lintDebug` and `:app:assembleRelease`.

---

## Building from Source

Requires **Android Studio** (or Android SDK Platform `37`) and **JDK 17+**.

```bash
git clone https://github.com/sanjan-github/ADialer.git
cd ADialer

# Run JVM unit tests (36 tests)
./gradlew :app:testDebugUnitTest

# Run Room migration & DAO instrumentation tests on a connected Android device
./gradlew :app:connectedDebugAndroidTest

# Run Android Lint and build Debug / Release APKs
./gradlew :app:lintDebug :app:assembleDebug :app:assembleRelease
```

APK outputs:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release (debug-signed for local sideloading): `app/build/outputs/apk/release/app-release.apk`

---

## Security & License

- **Security:** See [SECURITY.md](./SECURITY.md) for privacy guarantees and vulnerability reporting.
- **License:** Licensed under the [Apache License 2.0](./LICENSE).
