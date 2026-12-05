# ADialer

## What This Is

ADialer is an offline-first native Android application (Kotlin + Jetpack Compose + Material 3 Expressive) that lets you pick or enter any contact, choose a start date and time, set the number of recurring calls (`N`) and interval (`Δt`), and automatically place real carrier phone calls on that predetermined schedule — even when the phone is locked or in the background. It is built for personal sideloaded APK installation and real-device reliability across modern Android (API 26–37 / Android 8–17).

## Core Value

When a scheduled time arrives, ADialer reliably wakes the phone, guards against accidental calls with a 3-second Cancel Shield (plus pre-call alert chime), and automatically initiates the carrier phone call on schedule across all `N` recurring attempts.

## Requirements

### Validated

(None yet — ship v1.0 to validate on physical hardware)

### Active

- [ ] **SCHED-01..04**: Contact input / Contacts picker with emergency blocking (`SDK_INT >= 29` + fallback), M3 Date/Time pickers with minute-boundary grace, recurring count `N >= 1` & interval chips (`10s`..`1d`) + `"Test in 10s"` (`N = 1`, `"Places real call"` banner), Hybrid Stop Policy, Dual-SIM slot selector, Pre-Call Chime, Best-Effort Auto-Speakerphone, and 3s Cancel Shield (`0s` optional).
- [ ] **ENG-01..03**: Indexed Room `2.8.5` persistence (`exportSchema = true`, 500-row diagnostic trim), deterministic `< 15m` / `>= 15m` (`zoneId` DST grid) scheduling via `AlarmManager.setAlarmClock()` (`setPendingIntentCreatorBackgroundActivityStartMode` on API 34–36+) + paired `+2s` `DispatchWatchdogReceiver`, and post-unlock/reboot/time-change/permission-state re-hydration (`BOOT_COMPLETED` without `directBootAware`) with orphaned `DIALING`/`EVALUATING` recovery.
- [ ] **CALL-01..03 & CTRL-01**: Lockscreen-capable `CallDispatchActivity` (`exported="false"`, isolated `taskAffinity`, `SDK_INT >= 27` lockscreen flags, `SavedStateHandle` timer, capped busy-line deferral), Dual-SIM `CallPlacer`, foreground-started `specialUse` `CallMonitorService` (`sawOffhook` + `15s` `OFFHOOK` watchdog + `isMonitoringAttempt` fallback guard), parameterized `Calls._ID`-deduped `CallLog` polling, and trampoline-free live countdown shade controls (`Call Now`, `Skip Next`, `Stop Sequence`).
- [ ] **UI-01..03**: Edge-to-edge Material 3 Expressive + Dynamic Color Dashboard, Device Readiness Checklist (`Required` vs `Optional`, `canUseFullScreenIntent()`, OEM + Android 13–16 `"Allow restricted settings"` 3-dot guide), and 2-tab Execution & Diagnostic Log screen (`Copy Diagnostics`).

### Out of Scope

- **Default Phone / System Dialer replacement (`ROLE_DIALER` / `InCallService` — `DIAL-01`)** — deferred to `TODOS.md` (v2) because replacing the user's primary phone app and building a full InCall dialer screen slows down v1 delivery; `CallLog.Calls.DURATION` + manual Stop satisfies v1 hybrid stop-if-answered.
- **Calendar day-of-week recurrence (`SCHED-05`), Home screen Glance widget (`UI-04`), and JSON/CSV templates (`DATA-01`)** — deferred to `TODOS.md` (v2).
- **Cloud accounts, remote telemetry, Play Store policy trimming** — excluded permanently; ADialer is 100% local (`allowBackup="false"`), privacy-respecting, and built for personal APK sideloading.

## Context

- **Local Toolchain Verified:** Android Studio `2026.2.1` (`AI-262.9437.185`), Gradle `9.6.0`, AGP `9.4.1` (built-in Kotlin `2.2.10`), Compose BOM `2026.02.01`, Material3 `1.4.0`, Room `2.8.5`, Navigation Compose `2.10.2`, KSP `2.3.15`, Android SDK `android-37.0` (Android 17) & `build-tools 36.0.0`, JBR Java 25, `adb` present.
- **GitHub Landscape Studied:** `rrsaikat/AutoCallScheduler` (fails on process death via in-memory `Timer`), `gangulwar/Android-Call-Scheduler` (minimal Activity-only demo), `artemkaxboy/autoredial-ce` (valuable `CallLog` polling pattern in `TaskGetCallInfo`, but unsafe SQL concatenation, zero-flag `PendingIntent`, and legacy `AsyncTask`/`Timer`), `FossifyOrg/Phone` (clean `TelecomManager` + dual-SIM `PhoneAccountHandle` reference).
- **Android 14–17 Execution Realities:** Background `ACTION_CALL` from a `BroadcastReceiver` is blocked by Background Activity Launch (BAL) rules unless creator BAL opt-in (`setPendingIntentCreatorBackgroundActivityStartMode`) is used on `setAlarmClock`. `shortService` FGS times out at 3 minutes; `phoneCall` FGS requires `MANAGE_OWN_CALLS`; `specialUse` FGS requires `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. Sideloaded APKs face Android 13–16 Restricted Settings locks on special permissions unless guided explicitly.

## Constraints

- **Platform:** Native Android Kotlin (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`), Jetpack Compose, zero proprietary cloud SDKs.
- **Build System:** AGP `9.4.1` built-in Kotlin (`com.android.application`, no `org.jetbrains.kotlin.android`, KSP `2.3.15` with `RoomSchemaArgProvider` instead of `kapt` for Room `2.8.5`), `JvmTarget.JVM_17`, signed debug/release APKs.
- **Testing:** Offline JVM unit tests (state machine, interval math, validation, call-log evaluation, concurrency interleavings) + Room instrumentation tests + real APK build (`assembleDebug` / `assembleRelease` debug-signed) ready for Android Studio & phone sideloading.

## Key Decisions

| Decision | Rationale | Outcome |
|----------|-----------|---------|
| **D1:** Selective Expansion review mode | Deliver reliable scheduled calling in v1 plus critical safeguards (OEM Readiness, 3s Cancel Shield, Outcome Log) without v2 Dialer bloat | — Pending |
| **D2:** Hybrid recurring stop policy | Each schedule supports "Always call N times" or "Stop if answered" via deduplicated `CallLog` duration check + manual Stop without replacing default dialer | — Pending |
| **D3:** `setAlarmClock` (creator BAL) + `+2s` Watchdog + 3s Cancel Shield + Foreground `placeCall` | Beats Doze & Android 14–17 BAL restrictions reliably even when locked while preventing pocket dials | — Pending |
| **D4:** Material 3 Expressive + Dynamic Color | Native Compose M3 theming (`1.4.0` / BOM `2026.02.01`) with `enableEdgeToEdge()` light/dark adaptation | — Pending |
| **D5–D9:** Dual-SIM selector, Pre-call Chime + Best-Effort Speakerphone, Test-in-10s (`N=1`) + Presets, OEM/Sideload Checklist, Live Shade Controls | High-leverage user-approved cherry-picks that eliminate real-world dual-SIM hangs, OEM kills, and testing friction | — Pending |
| **D10:** GSD Workflow: YOLO + Standard (5 phases) | Deep upfront planning & adversarial review first, then clean end-to-end execution with phase verification | — Pending |

## Evolution

This document evolves at phase transitions and milestone boundaries.

**After each phase transition:**
1. Requirements invalidated? -> Move to Out of Scope with reason
2. Requirements validated? -> Move to Validated with phase reference
3. New requirements emerged? -> Add to Active
4. Decisions to log? -> Add to Key Decisions
5. "What This Is" still accurate? -> Update if drifted

---
*Last updated: 2026-12-05 after Round 2 adversarial specification sync*
