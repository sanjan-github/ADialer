# Requirements: ADialer

**Defined:** 2026-12-05
**Core Value:** When a scheduled time arrives, ADialer reliably wakes the phone, guards against accidental calls with a 3-second Cancel Shield (plus pre-call alert chime), and automatically initiates the carrier phone call on schedule across all `N` recurring attempts.

## v1 Requirements

### Contact & Schedule Setup

- [ ] **SCHED-01**: User can manually type a phone number or select a contact from the system Contacts picker, with validation, formatting normalization, and API-level-safe emergency-number blocking (`SDK_INT >= 29` `TelephonyManager` + `PhoneNumberUtils` + static fallback codes).
- [ ] **SCHED-02**: User can select initial start date and time via Material 3 modal `DatePicker` and `TimePicker` (defaulting to `now + 2 min`, with minute-boundary grace `>= now - 59_999L` clamped to `now + 2_000L` so choosing the current wall-clock minute never falsely fails).
- [ ] **SCHED-03**: User can set recurring call count (`N >= 1`) and interval (`Δt` in seconds, minutes, hours, or days) via numeric input or quick preset chips (`10s`, `30s`, `1m`, `5m`, `15m`, `1h`, `1d`) plus a `"Test in 10s"` quick-create trigger (`N = 1` default, explicit `"Places real call"` banner).
- [ ] **SCHED-04**: Per schedule, user can select stop policy (`Always call N times` vs `Stop early if answered`, noting voicemail `>0s` caveat), SIM slot (`System Default`, `SIM 1`, `SIM 2`), Pre-Call Alert Chime, Best-Effort Auto-Speakerphone, and 3-second Cancel Shield (with optional `0s` instant-dial toggle).

### Scheduling Engine & Persistence

- [ ] **ENG-01**: All schedules, per-attempt execution states (`matchedCallLogId`, `busyDeferralCount`), and diagnostic events (500-row `@Transaction` ring cap) persist in an indexed Room `2.8.5` SQLite database (`exportSchema = true`) surviving app swipe, process death, and reboot.
- [ ] **ENG-02**: Engine computes deterministic next-attempt timestamps (`callEndedAt + interval` for `< 15m`; smallest integer `m >= k` on `zoneId` wall-clock grid where `gridAt >= callEndedAt + 10_000L` for `>= 15m`) and schedules via `AlarmManager.setAlarmClock()` (with API 34/35/36+ creator BAL opt-in) plus paired external `+2s` `DispatchWatchdogReceiver` (`setExactAndAllowWhileIdle`).
- [ ] **ENG-03**: Static manifest receiver re-hydrates active schedules on `BOOT_COMPLETED` (already delivered strictly post-CE-unlock without `directBootAware`), `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, first resolving any orphaned `DIALING`/`EVALUATING` attempts cleanly, staggering `<= 10m` overdue triggers (`+10s + idx*15s`), and advancing/flagging `> 10m` overdue triggers.

### Call Execution, Monitoring & Controls

- [ ] **CALL-01**: `CallDispatchActivity` (`exported="false"`, isolated `taskAffinity`, `singleTop` + `onNewIntent` same-schedule vs cross-schedule guard, `SDK_INT >= 27` lockscreen flags with API 26 fallback, `SavedStateHandle` resize-safe shield deadline, Back-press locked during 3s shield, `finish()` on completion) cancels `AlarmClock` + `Watchdog`, plays chime/vibration if enabled, runs 3s Cancel Shield (`Call Now`, `Skip This`, `Stop Sequence`), caps busy-line `+30s/+60s` deferrals at 5 via `TelecomManager.isInCall()`, atomically claims `DIALING`, and starts foreground `CallMonitorService` (or `20s` `isInCall()`-guarded fallback alarm if FGS blocked) before dialing.
- [ ] **CALL-02**: `CallPlacer` resolves SIM `PhoneAccountHandle` strictly via `CAPABILITY_SIM_SUBSCRIPTION` + API 30+ `getSubscriptionId(handle)` or API 26–29 `subId`/`iccId` match (failing explicitly as `FAILED_TELECOM` if bound SIM removed) and calls `TelecomManager.placeCall()` with `EXTRA_START_CALL_WITH_SPEAKERPHONE` hint (or `ACTION_CALL` fallback).
- [ ] **CALL-03**: Foreground-started `CallMonitorService` (`specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` and `SDK_INT >= 34` gate) and manifest `PHONE_STATE` fallback (guarded via `!CallMonitorService.isMonitoringAttempt(attemptId)`, no `>5s` delay) enforce `sawOffhook == true`, `15s` `OFFHOOK` timeout watchdog, best-effort `AudioManager.setCommunicationDevice()` speakerphone routing & `IDLE` reset, atomic `DIALING -> EVALUATING` Room claim, safe parameterized `CallLog` polling (`DATE >= placedAtMillis - 1_500L`, `_ID` deduplication, `NumberComparator` / `PhoneNumberUtils.compare`), hybrid stop-if-answered evaluation, and next-attempt scheduling using partitioned notification IDs.
- [ ] **CTRL-01**: Persistent live countdown notification (`NotificationCompat` chronometer) displays `Attempt k/N` and next trigger countdown while `ACTIVE`, with direct `Call Now` (`PendingIntent.getActivity`, zero trampoline), `Skip Next`, and `Stop Sequence` (`ShadeActionReceiver` `goAsync()`) controls.

### Material 3 Expressive UX & Device Readiness

- [ ] **UI-01**: Edge-to-edge Material 3 Expressive UI with Dynamic Color shows Dashboard filterable status badges (`Dialing`, `Waiting`, `Paused`, `Attention Needed`, `History`), live countdown ticker, enable/pause switches, active-edit safety rules, and `+ Schedule Call` Extended FAB.
- [ ] **UI-02**: Device Readiness Checklist distinguishes **Required** (`CALL_PHONE`, `READ_PHONE_STATE`, `SCHEDULE_EXACT_ALARM` API 31+, `POST_NOTIFICATIONS` API 33+) vs **Optional/Recommended** (`USE_FULL_SCREEN_INTENT` `canUseFullScreenIntent()` API 34+, `READ_CONTACTS`, `READ_CALL_LOG`, `IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW`), with 1-tap Settings launchers, `Build.MANUFACTURER` OEM guides, and Android 13–16 `"Allow restricted settings"` 3-dot walkthrough.
- [ ] **UI-03**: Execution & Diagnostic Log screen displays two tabs (`Call Attempts` and `Diagnostic Traces`) with outcome/duration details and a `Copy Diagnostics` button.

## v2 Requirements

Deferred to `TODOS.md` for future milestones:

- **DIAL-01** (`V2-1`): Optional Default Phone App (`RoleManager.ROLE_DIALER` + `InCallService`) for exact real-time `Call.STATE_ACTIVE` pickup detection and programmatic call hangup timeout.
- **SCHED-05** (`V2-2`): Calendar day-of-week recurrence rules (e.g., every Mon/Wed/Fri at 09:00).
- **UI-04** (`V2-3`): Home screen Jetpack Glance widget showing next scheduled call and quick Pause/Resume.
- **DATA-01** (`V2-4`): Bulk schedule import/export (JSON/CSV) and reusable call templates.

## Out of Scope

| Feature | Reason |
|---------|--------|
| Cloud account / sync backend | ADialer is 100% local and offline-first (`allowBackup="false"`) for privacy and zero server maintenance |
| VoIP / SIP custom audio calling | App places real carrier cellular calls via `TelecomManager`, not VoIP media streams |
| Google Play policy trimming | User builds and sideloads personal APK directly |

## Traceability

| Requirement | Phase | Status |
|-------------|-------|--------|
| ENG-01 | Phase 1 | Implemented (Host Verified) |
| ENG-02 | Phase 1 | Implemented (Host Verified) |
| SCHED-01 | Phase 1 | Implemented (Host Verified) |
| ENG-03 | Phase 2 | Implemented (Host Verified) |
| CALL-01 | Phase 2 | Implemented (Host Verified) |
| CALL-02 | Phase 2 | Implemented (Host Verified) |
| CALL-03 | Phase 3 | Implemented (Host Verified) |
| CTRL-01 | Phase 3 | Implemented (Host Verified) |
| SCHED-02 | Phase 4 | Implemented (Host Verified) |
| SCHED-03 | Phase 4 | Implemented (Host Verified) |
| SCHED-04 | Phase 4 | Implemented (Host Verified) |
| UI-01 | Phase 4 | Implemented (Host Verified) |
| UI-02 | Phase 4 | Implemented (Host Verified) |
| UI-03 | Phase 4 | Implemented (Host Verified) |

**Coverage:**
- v1 requirements: 14 total
- Mapped to phases: 14
- Unmapped: 0 ✓

---
*Requirements defined: 2026-12-05*
*Last updated: 2026-12-05 after adversarial technical review fixes*
