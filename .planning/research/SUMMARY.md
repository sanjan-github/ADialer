# Research Summary: ADialer

## Stack & Toolchain

Build with **Gradle 9.6.0 + AGP 9.4.1** (built-in Kotlin `2.2.10`, Compose Compiler `2.2.10`, KSP `2.3.15`), **Jetpack Compose BOM `2026.02.01` + Material 3 `1.4.0`** (Dynamic Color / Expressive tokens), **Room `2.8.5`** (with `RoomSchemaArgProvider` `CommandLineArgumentProvider` for Configuration-Cache-safe `room.schemaLocation`) + Navigation `2.10.2`, and manual `AppContainer` DI. `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37` (matching local `android-37.0` SDK), `JvmTarget.JVM_17`, and debug-signed `release` config for sideloadable APKs.

## Key Architectural Findings

1. **Table Stakes & Differentiators:** GitHub open-source call schedulers fail mainly on process death (`Timer` instead of `AlarmManager`), Android 14–17 BAL creator opt-in (`setPendingIntentCreatorBackgroundActivityStartMode` with `ALLOW_ALWAYS` on API 36+ / `ALLOWED` on API 34–35 + external `+2s` `DispatchWatchdogReceiver`), dual-SIM hangs (`CAPABILITY_SIM_SUBSCRIPTION` + API-level-safe `subscriptionId`/`iccId` match), and unsafe `CallLog` polling (`Calls._ID` deduplication + `PhoneNumberUtils.compare`).
2. **Watch Out For:**
   - Do NOT apply `org.jetbrains.kotlin.android` or `kapt` under AGP 9.4.1.
   - Do NOT start any Foreground Service from a background `BroadcastReceiver`, never route `Call Now` through a `BroadcastReceiver` (API 31+ notification trampoline ban), never use `shortService` (3-min limit) or `phoneCall` FGS (`MANAGE_OWN_CALLS` required), and always declare `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` on `specialUse` FGS.
   - Partition Notification IDs (`scheduleId.toInt()` vs FGS `900_001` vs Watchdog `1_000_000+` vs Error `2_000_000+`), guard API 27+ `setShowWhenLocked()` / API 29+ `isEmergencyNumber()` / API 30+ `getSubscriptionId()`, and sweep orphaned `DIALING`/`EVALUATING` rows on `BOOT_COMPLETED` (delivered post-CE-unlock without `directBootAware`).

## Implications for Roadmap

Slice ADialer v1 cleanly into 5 verifiable phases:
1. **Phase 1 — Foundation, Room Schema & Pure Scheduling Engine:** Gradle/AGP 9.4.1 + KSP 2.3.15 scaffold, Room `2.8.5` schema/DAOs, `ScheduleStateMachine` + `IntervalPolicy` + `PhoneValidator` + `CallLogMatcher` (`NumberComparator`) with JVM unit tests.
2. **Phase 2 — AlarmClock Trigger, Cancel Shield & Dual-SIM Telecom Bridge:** `AlarmScheduler` (`setAlarmClock` + creator BAL opt-in + `+2s` watchdog), `CallDispatchActivity` (3s Cancel Shield, `SavedStateHandle`, `onNewIntent`, `finish()`), `CallPlacer` (`CAPABILITY_SIM_SUBSCRIPTION`), `BootAndPackageReceiver`.
3. **Phase 3 — Call Monitoring, Hybrid Stop-If-Answered & Live Shade Controls:** `CallMonitorService` (`specialUse` FGS, `sawOffhook`, `15s` watchdog, `isMonitoringAttempt` fallback guard), `PhoneStateFallbackReceiver`, parameterized `CallLog` polling (`_ID` dedup), trampoline-free notification controls (`Call Now` Activity, `Skip Next`, `Stop`).
4. **Phase 4 — Material 3 Expressive UI, Contact Picker & Readiness Wizard:** Edge-to-edge Home dashboard, `ScheduleEditorSheet` (M3 date/time pickers with minute grace, preset chips, `"Test in 10s"` `N=1` real-call trigger, SIM picker), `ReadinessScreen` (Required vs Optional + sideload & OEM guides), 2-tab `ExecutionLogScreen` (`Copy Diagnostics`).
5. **Phase 5 — Verification, Hardening & APK Packaging:** Host unit/Room tests, `lintDebug`, signed debug & release APK generation, real-device sideload & 10-second live test runbook.
