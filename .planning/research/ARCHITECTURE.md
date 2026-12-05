# Architecture Research: ADialer

## High-Level Component Architecture

ADialer follows a 4-layer **Offline-First Clean Architecture**:

1. **UI Layer (`ui/`) — Jetpack Compose Material 3 Expressive**
   - `SchedulesScreen`: Dashboard with Readiness status pill, filterable status chips (`Dialing`, `Waiting`, `Paused`, `Attention Needed`, `History`), live countdown ticker, `+ Schedule Call` Extended FAB, and `Test in 10s` quick-create trigger (`N = 1` default, explicit `"Places real call"` banner).
   - `ScheduleEditorSheet`: Modal bottom sheet / dialog for Contact (manual + system picker), M3 `DatePicker` / `TimePicker`, Call Count `N`, Interval (`value + unit` + quick chips), Hybrid Stop Mode (`Always call N` vs `Stop early if answered`, noting voicemail `>0s` nuance), Dual-SIM selector, Pre-Call Alert Chime, Best-Effort Auto-Speakerphone, and 3s Cancel Shield toggle.
   - `ReadinessScreen`: Required vs Optional permission checks (`SDK_INT`-gated), 1-tap Settings deep links (including `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` on API 34+), OEM guidance (`Build.MANUFACTURER`), and Android 13–16 `"Allow restricted settings"` 3-dot guide.
   - `ExecutionLogScreen`: Two tabs (`Call Attempts` and `Diagnostic Traces`) plus `Copy Diagnostics` action.
   - `CallDispatchActivity`: Lockscreen-capable (`SDK_INT >= 27` `setShowWhenLocked(true)`/`setTurnScreenOn(true)` with API 26 `WindowManager.LayoutParams` fallback), `exported="false"`, isolated `taskAffinity`, `launchMode="singleTop"`, `onNewIntent()` checking `incomingScheduleId == currentScheduleId` (skip-shield if `EXTRA_SKIP_SHIELD`, ignore duplicate, defer `+30s` only if different schedule), `CallDispatchViewModel` persisting `shieldDeadlineElapsedRealtimeMs` & `chimePlayed`, calling `finish()` on all terminal dispatch outcomes.

2. **Scheduling & Orchestration Layer (`scheduler/`)**
   - `ScheduleStateMachine`, `IntervalPolicy`, `PhoneValidator`, & `CallLogMatcher` (pure Kotlin, zero `android.*` imports — `Clock`, `EmergencyNumberChecker`, `NumberComparator` injected via interfaces):
     - `ScheduleStatus`: `ACTIVE`, `PAUSED`, `ATTENTION_NEEDED`, `COMPLETED_ALL`, `COMPLETED_ANSWERED`, `CANCELLED`.
     - `CallAttemptOutcome`: `PENDING`, `DIALING`, `EVALUATING`, `ANSWERED_LIKELY`, `UNANSWERED_OR_BUSY`, `UNKNOWN_CALL_LOG`, `SKIPPED`, `CANCELLED_BY_USER`, `FAILED_BUSY_LINE`, `FAILED_TELECOM`, `FAILED_PERMISSION`.
     - Short intervals (`< 15m`): `callEndedAt + intervalMs`. Long intervals (`>= 15m`): smallest `m >= k` on `ZonedDateTime` / `zoneId` wall-clock grid where `gridAt >= callEndedAt + 10_000L`.
   - `AlarmScheduler`: Schedules `AlarmManager.setAlarmClock` targeting `CallDispatchActivity` with API 34/35/36+ creator BAL opt-in (`setPendingIntentCreatorBackgroundActivityStartMode`) + paired `+2s` `AlarmManager.setExactAndAllowWhileIdle` `DispatchWatchdogReceiver` (cancelled alongside `AlarmClock` in `CallDispatchActivity` / `claimForDialing`). Every `PendingIntent` uses namespaced `adialer://schedule/{id}/{kind}` URIs and unique `requestCode = scheduleId.toInt() * 10 + kindOffset`.
   - `BootAndPackageReceiver`: Handles `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (without `directBootAware`, so `BOOT_COMPLETED` already fires strictly post-CE-unlock; static receivers cannot receive `ACTION_USER_UNLOCKED`). Sweeps orphaned `DIALING`/`EVALUATING` attempts on `ACTIVE` schedules first via `finishEvaluation()`, then re-arms pending schedules (overdue `<= 10m` staggered `+10s + idx*15s`; overdue `> 10m` advances `>= 15m` grid or marks `ATTENTION_NEEDED`).
   - `ShadeActionReceiver`: Handles `Skip Next` and `Stop Sequence` inside `goAsync()`. **Important:** Shade `Call Now` is wired directly to `PendingIntent.getActivity(..., CallDispatchActivity)` (`EXTRA_SKIP_SHIELD = true`) to comply with Android 12+ Notification Trampoline bans!

3. **Telephony & Monitoring Layer (`telephony/`)**
   - `CallPlacer`: Checks `TelecomManager.isInCall()` (API 21+, guarded by `READ_PHONE_STATE`), resolves selected SIM `PhoneAccountHandle` strictly via `PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION` + API 30+ `getSubscriptionId(handle)` or API 26–29 `subId`/`iccId` match (never blind indexing), attaches `EXTRA_START_CALL_WITH_SPEAKERPHONE` if requested, and calls `TelecomManager.placeCall()` (fallback to `ACTION_CALL`).
   - `CallMonitorService`: Foreground Service (`foregroundServiceType="specialUse"` with mandatory `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, `SDK_INT >= 34` gated) started from foreground `CallDispatchActivity`. Tracks active `attemptId` via `isMonitoringAttempt(attemptId)`, enforces `sawOffhook == true`, runs `15s` `OFFHOOK` timeout watchdog, applies guarded `AudioManager.setCommunicationDevice()` when `OFFHOOK`, clears speakerphone on `IDLE`, claims atomic `DIALING -> EVALUATING` lock in Room, polls `CallLogHelper`, invokes `ScheduleEngine.onAttemptEvaluated()`, and stops self.
   - `PhoneStateFallbackReceiver`: Manifest `PHONE_STATE` receiver taking over at any elapsed time `>= 0ms` whenever `!CallMonitorService.isMonitoringAttempt(attemptId)` and `outcome == DIALING`, sharing the atomic `DIALING -> EVALUATING` Room guard (plus `20s` fallback alarm armed only if `startMonitor()` fails, guarded by `!TelecomManager.isInCall()` so active >20s calls re-defer `+20s` instead of terminating early).
   - `CallLogHelper`: Parameterized `Calls.TYPE = ? AND Calls.DATE >= ?` (`placedAtMillis - 1_500L`), excludes previously matched `Calls._ID`s, and delegates number comparison to `AndroidNumberComparator` (`PhoneNumberUtils.compare`).

4. **Data Layer (`data/`) — Room `2.8.5` SQLite (`exportSchema = true`)**
   - `ScheduleEntity`, `CallAttemptEntity` (with `matchedCallLogId`, `busyDeferralCount`), and `DiagnosticLogEntity` (500-row cap enforced in `@Transaction` insert).
   - Partitioned Notification IDs: schedule countdown (`scheduleId.toInt()`), `CallMonitorService` FGS (`900_001`), Watchdog FSI (`1_000_000 + scheduleId.toInt()`), and Error/Alert (`2_000_000 + scheduleId.toInt()`).
