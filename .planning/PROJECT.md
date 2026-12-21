# ADialer v2.0

## What This Is

ADialer is an offline-first native Android call and SMS scheduling application built with Kotlin, Jetpack Compose, and Material 3. Users schedule single or recurring carrier phone calls and SMS messages for any contact or phone number, choosing start date/time, repeat count (`N`), cadence (`Δt`), and SIM slot (`SIM 1` / `SIM 2` / `System Default`), with reliable lockscreen/background execution, theme personalization (`System`, `Light`, `Dark`, and pure `#000000` `AMOLED`), 1-tap task repeating, and clean consumer-grade Activity Logs.

## Core Value

Every scheduled call or SMS must fire deterministically on time — even across Doze mode, screen lock, dual-SIM configurations, and device reboots — with zero cloud dependency and zero leaked PII.

## Requirements

### Validated

- ✓ **CALL-01**: Exact `AlarmManager.setAlarmClock()` scheduling with API 34–36+ creator BAL opt-in and `+2s` `DispatchWatchdogReceiver` fallback — v1.0.0
- ✓ **CALL-02**: Lockscreen-capable 3s Cancel Shield (`CallDispatchActivity`) with pre-call chime/vibration, resize-safe countdown, and busy-line deferral (max 5 backoffs) — v1.0.0
- ✓ **CALL-03**: Dual-SIM slot/subscription resolution (`CallPlacer`), foreground `specialUse` `CallMonitorService`, and `Calls._ID`-deduplicated `CallLog` evaluation — v1.0.0
- ✓ **CALL-04**: Reboot, package-replace, time/timezone, and exact-alarm-grant recovery (`BootAndPackageReceiver` + `ScheduleEngine`) — v1.0.0
- ✓ **CALL-05**: Device Readiness checklist (`ReadinessHelper`, `ReadinessScreen`) with Android 13–17 Restricted Settings guidance — v1.0.0

### Active

- [ ] **SET-01..04**: Dedicated Settings screen (`SettingsScreen`) backed by instant-read `AppSettingsRepository` (`SharedPreferences` + `StateFlow`) for Appearance, Task Defaults, Readiness link, and Developer Mode.
- [ ] **THEME-01..04**: `System`, `Light`, and `Dark` modes plus `Pure Black (AMOLED)` (`#000000` background/surface + stepped `surfaceContainer*` hierarchy) and `Dynamic Color` toggle, synced to dynamic `enableEdgeToEdge` bar styles in `MainActivity` and `CallDispatchActivity`.
- [ ] **SMS-01..07**: Offline Dual-SIM Carrier SMS scheduling (`SmsManager.createForSubscriptionId`), silent background dispatch (`SmsDispatchReceiver`), `SMS_SENT` / `SMS_DELIVERED` carrier receipt aggregation (`SmsReceiptReceiver`), multipart segment counter, quick SMS templates/snippets, `Send Now` / `Skip` / `Stop` shade controls, and `SEND_SMS` Readiness integration.
- [ ] **REPEAT-01..03**: Homepage `"Repeat Last"` quick bar for the most recent task and per-card `"Repeat"` action on all tasks (including History), opening a unified `Call | Message` `ScheduleEditorSheet` pre-filled with the source configuration and quick start-time offsets (`+1m`, `+5m`, `+15m`, `+1h`).
- [ ] **LOG-01..03**: Humanized display labels across all attempt outcomes, schedule statuses, and legacy/new trace messages via `OutcomeDisplayFormatter` — zero raw underscore enum strings shown to users.
- [ ] **HIST-01..02**: Homepage `History` and `All` list terminal entries sorted strictly descending (`updatedAtMillis DESC, id DESC`), while upcoming active schedules remain ascending (`nextTriggerAtMillis ASC`).
- [ ] **DEV-01..03**: Settings `"Developer Mode"` toggle (default `OFF`) hiding `"Test 10s"` quick-test controls, `isTest` quick-test runs, and internal `Diagnostic Traces` ("testing logs") from normal users while preserving full debug tools when enabled.

### Out of Scope

- **Default Phone / Dialer role (`ROLE_DIALER` + `InCallService`)** — deferred to `TODOS.md` (replaces user's primary system phone UI; excessive scope for v2.0).
- **Calendar day-of-week recurrence rules & Glance home-screen widget** — deferred to `TODOS.md`.
- **Local JSON schedule backup/export** — explicitly skipped by user in CEO Review (`D10`) to keep v2.0 tightly scoped.
- **Silent third-party app automation (WhatsApp/Telegram via AccessibilityService)** — excluded; fragile, violates Android security boundaries, fails on locked screens.
- **Cloud accounts, analytics, or `INTERNET` permission** — permanently excluded; ADialer remains 100% offline.

## Context

- **Brownfield Codebase:** AGP `9.4.1`, Kotlin `2.2.10`, Compose BOM `2026.02.01`, Material 3 `1.4.0`, Room `2.8.5` (v1 schema exported at `app/schemas/com.adialer.app.data.ADialerDatabase/1.json`), Navigation Compose `2.10.2`, KSP `2.3.15`, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`.
- **Target Verification Hardware:** Connected Samsung Galaxy M34 (`SM-M346B`, serial `RZCW82182GR`) running **Android 17 (API 37)** with active Jio SIM (`simSlotIndex=0`, `subscriptionId=1`) and v1.0.0 `com.adialer.app` already installed — meaning Room `Migration(1, 2)` is mandatory to prevent upgrade crashes.
- **Google Android CLI & Skills Installed:** `android.exe` (`1.1.17123800`) + official skills (`edge-to-edge`, `android-intent-security`, `android-permissions-security`, `jetpack-compose-performance`, `testing-setup`).

## Constraints

- **Offline & Privacy:** Zero `INTERNET` permission, `allowBackup="false"`, mask phone numbers AND redact SMS message bodies in any exported diagnostic text.
- **Android 13–17 Sideload Restrictions:** `SEND_SMS` is hard-restricted on sideloaded APKs; must handle runtime denial/restricted settings gracefully without crashes and guide users via `ReadinessScreen`.
- **Non-Destructive Upgrade:** Room `Migration(1, 2)` must preserve all existing v1.0 schedules, attempts, and logs cleanly.
- **UI Craft (`impeccable` Operate mode):** Familiar Material 3 controls, crisp AMOLED contrast, `adjustResize` + `imePadding` / `WindowInsetsRulers`, zero startup theme flash.

## Key Decisions

| Decision | Rationale | Outcome |
|----------|-----------|---------|
| **D1:** Selective Expansion + GSD YOLO | Deliver all 7 requested updates plus cohesive UX polish (SMS receipts, quick time chips, snippets, Developer Mode) without bloat | Approved |
| **D2 & D6:** Offline Dual-SIM Carrier SMS + Silent Background Dispatch + Receipts | Matches ADialer's offline reliability without waking the screen unnecessarily for texts | Approved |
| **D3 & D9 (User override):** Settings `"Developer Mode"` toggle (default `OFF`) | Hides internal `Diagnostic Traces` ("testing logs") and `Test 10s` controls from normal users while keeping full debug power one switch away | Approved |
| **D4 & D7:** Unified `Call \| Message` Editor + `"Repeat Last"` + Per-Card `"Repeat"` + Quick Time Chips | Eliminates duplicate form code and lets users repeat any previous/selected task in 2 taps safely | Approved |
| **D5:** Theme (`System/Light/Dark` + `AMOLED` + `Dynamic`) + Task Defaults + Readiness + Developer Mode in Settings | Saves repeated clicks when scheduling and keeps `MainActivity` + `CallDispatchActivity` visually unified | Approved |
| **D8:** Quick SMS Templates / Snippets | Preset + custom saved phrases inside SMS composer for fast recurring messaging | Approved |
| **D10:** Local JSON Backup / Restore | Explicitly skipped by user to keep v2.0 focused | Skipped |

## Evolution

This document evolves at phase transitions and milestone boundaries.

---
*Last updated: 2026-12-07 after GSD + CEO Review scope lock*
