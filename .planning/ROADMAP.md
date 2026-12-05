# Roadmap: ADialer

**Milestone:** v1.0 (Predetermined Scheduled Recurring Caller APK)
**Mode:** GSD Standard (5 Phases, YOLO auto-advance after Master Plan approval)

## Overview

| # | Phase | Goal | Requirements | Success Criteria |
|---|-------|------|--------------|------------------|
| 1 | Foundation, Schema & Scheduling Domain | AGP 9.4.1 Compose project, Room `2.8.5` schema + KSP export, and unit-tested scheduling/validation domain | ENG-01, ENG-02, SCHED-01 | 4 |
| 2 | AlarmClock Engine & Telecom Dispatch Bridge | Exact wake alarms + `+2s` watchdog, lockscreen 3s Cancel Shield, dual-SIM call placement, reboot recovery | ENG-03, CALL-01, CALL-02 | 4 |
| 3 | Call Monitor, Hybrid CallLog & Shade Controls | Foreground `specialUse` call monitor, `sawOffhook` + `15s` watchdog, atomic `EVALUATING` CallLog poll, shade controls | CALL-03, CTRL-01 | 4 |
| 4 | Material 3 Expressive UI & Device Readiness | Edge-to-edge M3 UI: Dashboard, Editor Sheet, 10s Quick Trigger, Readiness Wizard, 2-tab Logs + Copy Diagnostics | SCHED-02, SCHED-03, SCHED-04, UI-01, UI-02, UI-03 | 5 |
| 5 | Verification, Hardening & Sideload APK Build | Full JVM/Room test suite, static security/lint verification, signed APK outputs, and device test runbook | All v1 | 4 |

---

### Phase 1: Foundation, Schema & Scheduling Domain
**Goal:** Establish an AGP 9.4.1 / Compose BOM 2026.02.01 / KSP 2.3.15 Android project (`JvmTarget.JVM_17`, Configuration-Cache-safe `RoomSchemaArgProvider`) with Room `2.8.5` persistence and deterministic scheduling/validation logic proven by JVM unit tests.
**Requirements:** ENG-01, ENG-02, SCHED-01
**UI hint:** no
**Success Criteria:**
1. Gradle sync and `:app:testDebugUnitTest` run cleanly under Gradle 9.6.0 + AGP 9.4.1 + KSP 2.3.15 with Room schema JSON exported via `RoomSchemaArgProvider`.
2. Room entities (`ScheduleEntity`, `CallAttemptEntity`, `DiagnosticLogEntity`) enforce atomic `claimForDialing` (`PENDING -> DIALING`) & `claimForEvaluation` (`DIALING -> EVALUATING`) & `finishEvaluation` (`EVALUATING -> FINAL`) queries plus 500-row diagnostic log trim.
3. Pure Kotlin `ScheduleStateMachine` and `IntervalPolicy` compute short cooldown intervals (`< 15m`) and DST-preserving `zoneId` grid steps (`>= 15m`), handle Skip/Cancel/Busy accounting, and reject invalid/past/emergency numbers cleanly.
4. `PhoneValidator` (`EmergencyNumberChecker`) and `CallLogMatcher` (`NumberComparator`) run with zero `android.*` imports in `domain/` and handle international/formatted/short inputs safely across API 26–37.

### Phase 2: AlarmClock Engine & Telecom Dispatch Bridge
**Goal:** Reliably wake the device on predetermined schedule (including locked/background states and post-reboot), run the resize-safe 3-second Cancel Shield, and initiate carrier calls with safe Dual-SIM selection.
**Requirements:** ENG-03, CALL-01, CALL-02
**UI hint:** yes
**Success Criteria:**
1. `AlarmScheduler` schedules `AlarmManager.setAlarmClock()` with API 34/35/36+ creator BAL opt-in, namespaced `PendingIntent`s, and paired `+2s` `DispatchWatchdogReceiver` (`setExactAndAllowWhileIdle`).
2. `CallDispatchActivity` (`exported="false"`, isolated `taskAffinity`, `singleTop` + `onNewIntent` same-schedule vs cross-schedule handling, `SDK_INT >= 27` lockscreen flags with API 26 fallback, `SavedStateHandle` `shieldDeadlineElapsedRealtimeMs`, `finish()` on completion) cancels `AlarmClock` + `Watchdog`, executes chime/vibrate, 3s Cancel Shield, capped busy-line deferral (`maxBusyDeferrals = 5` via `TelecomManager.isInCall()`), and calls `TelecomManager.placeCall()`.
3. `CallPlacer` resolves `PhoneAccountHandle` via `CAPABILITY_SIM_SUBSCRIPTION` + API 30+ `getSubscriptionId` or API 26–29 `subId`/`iccId` match (failing explicitly as `FAILED_TELECOM` when bound SIM absent) and passes `EXTRA_START_CALL_WITH_SPEAKERPHONE`.
4. `BootAndPackageReceiver` safely handles `BOOT_COMPLETED` (delivered post-CE-unlock without `directBootAware`), `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, first resolving orphaned `DIALING`/`EVALUATING` attempts and staggering overdue triggers cleanly.

### Phase 3: Call Monitor, Hybrid CallLog & Shade Controls
**Goal:** Detect call completion accurately without dual-`IDLE` races, evaluate answered vs unanswered attempts cleanly, advance recurring sequences, and expose trampoline-free notification controls.
**Requirements:** CALL-03, CTRL-01
**UI hint:** no
**Success Criteria:**
1. Foreground-started `CallMonitorService` (`specialUse` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, `SDK_INT >= 34` gated) enforces `sawOffhook == true`, `15s` `OFFHOOK` timeout watchdog, best-effort `setCommunicationDevice()` speakerphone + `IDLE` cleanup, and shares atomic `DIALING -> EVALUATING` Room guard with `PhoneStateFallbackReceiver` (`!isMonitoringAttempt`, no `>5s` delay, plus `20s` fallback alarm when FGS start fails).
2. `CallLogHelper` queries `Calls.DATE >= placedAtMillis - 1_500L` with parameterized SQL, excludes already-matched `Calls._ID`s, and compares numbers via `AndroidNumberComparator` (`PhoneNumberUtils.compare`).
3. `ScheduleEngine` advances `completedCalls`, applies `stopIfAnswered`, schedules next alarm or finishes sequence inside one `@Transaction` checked against `status == ACTIVE`.
4. Partitioned persistent live chronometer notification renders `Attempt k/N` countdown with direct `PendingIntent.getActivity` `Call Now` (no trampoline) and `goAsync()` `Skip Next` / `Stop Sequence` actions.

### Phase 4: Material 3 Expressive UI & Device Readiness
**Goal:** Deliver an edge-to-edge, wallpaper-adaptive Material 3 Expressive interface covering schedule management, 10s quick trigger, OEM/sideload permission guidance, and two-tab diagnostics.
**Requirements:** SCHED-02, SCHED-03, SCHED-04, UI-01, UI-02, UI-03
**UI hint:** yes
**Success Criteria:**
1. Edge-to-edge Home Dashboard displays status chips (`Dialing`, `Waiting`, `Paused`, `Attention Needed`, `History`), live countdowns, pause/resume switches, active-edit safeguards, and `+ Schedule Call` Extended FAB.
2. `ScheduleEditorSheet` provides manual input + Contacts Picker, M3 `DatePicker`/`TimePicker` (with minute-boundary grace), count `N`, preset chips + custom interval, `"Test in 10s"` quick trigger (`N=1`, `"Places real call"` banner), Hybrid Stop toggle (with voicemail note), Dual-SIM selector, Chime, Best-Effort Speakerphone, and Shield toggle.
3. Device Readiness screen evaluates Required vs Optional permissions live (`SDK_INT`-gated, including `canUseFullScreenIntent()`, `READ_PHONE_STATE`, `POST_NOTIFICATIONS`), 1-tap Settings launchers, `Build.MANUFACTURER` tips, and Android 13–16 `"Allow restricted settings"` 3-dot walkthrough.
4. Execution & Diagnostic Log screen displays `Call Attempts` and `Diagnostic Traces` tabs with CallLog duration and failure reasons.
5. `Copy Diagnostics` button exports a masked diagnostic summary (`+91 ••••••3210`) cleanly to the clipboard without exposing full raw phone numbers.

### Phase 5: Verification, Hardening & Sideload APK Build
**Goal:** Prove end-to-end correctness across unit tests, Room persistence tests, Android Lint, and build signed ready-to-install APK artifacts for Android Studio / phone testing.
**Requirements:** All v1 requirements
**UI hint:** no
**Success Criteria:**
1. Full JVM unit test suite (`ScheduleStateMachine`, `IntervalPolicy`, `PhoneValidator`, `CallLogMatcher`, concurrency interleavings) and Room DAO tests pass 100%.
2. `./gradlew lintDebug` passes with zero critical permission, exported-component, or API-level (`SDK_INT`) errors.
3. `./gradlew assembleDebug` and signed `:app:assembleRelease` produce valid installable `.apk` files inside `app/build/outputs/apk/`.
4. Device sideload & 10-second live test runbook covers Restricted Settings unlock, Readiness verification, and lockscreen test call checklist.
