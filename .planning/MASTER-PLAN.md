# Master Plan & CEO Review: ADialer v1.0

**Project:** ADialer (Offline Native Android Scheduled Recurring Caller)
**Workspace:** `c:\Users\TestUser\Documents\GitHub\ADialer`
**Mode:** `SELECTIVE EXPANSION` (D1)
**Review Depth:** Implementation-ready (Revision 3 — post Round 2 Adversarial Verification)
**Date:** 2026-12-05

---

## Decision Ledger

| ID & Owner | Contract & Evidence | Current | Proposed | Status | Exact Approval & Scope |
|---|---|---|---|---|---|
| `D1` (0E) | Review Mode; greenfield Android APK (`ADialer`) | Empty git repo | `SELECTIVE EXPANSION` | Approved | User selected `A1`: v1 core + safeguards, defer `ROLE_DIALER` |
| `D2` (0A/Sec1) | Recurring call stop policy (`TelephonyCallback` `OFFHOOK` limit verified) | Unset | Hybrid per schedule (`Always N` OR `Stop if answered` via deduplicated `CallLog.Calls.DURATION > 0` + manual Stop) | Approved | User selected `A1` (`D2`): hybrid per schedule |
| `D3` (Sec1/Sec2) | Lockscreen & BAL trigger (`android-37.0` `ActivityOptions` creator BAL + `setAlarmClock` + external `+2s` watchdog) | Unset | `setAlarmClock` + `+2s` `DispatchWatchdogReceiver` + `CallDispatchActivity` (3s Cancel Shield) + foreground `placeCall` | Approved | User selected `A1` (`D3`): 3s Cancel Shield + optional `0s` toggle |
| `D4` (Sec11) | UI Design System; Compose BOM `2026.02.01` + Material 3 `1.4.0` cached | Unset | Material 3 Expressive + Dynamic Color + `enableEdgeToEdge()` | Approved | User selected `A1` (`D4`): Compose M3 dynamic theming |
| `D5` (0G) | Dual-SIM routing (`CAPABILITY_SIM_SUBSCRIPTION` + API 30+ `getSubscriptionId` / API 26–29 `subId`+`iccId` match) | Unset | Add per-schedule `SIM 1 / SIM 2 / Default` selector | Approved | User selected `A1` (`D5`): include in v1 |
| `D6` (0G) | Pre-call chime & best-effort auto-speakerphone | Unset | Add chime/vibration + `EXTRA_START_CALL_WITH_SPEAKERPHONE` + guarded `setCommunicationDevice()` on `OFFHOOK` | Approved | User selected `A1` (`D6`): include in v1, UI labeled best-effort |
| `D7` (0G) | `"Test in 10s"` (`N=1` default, `"Places real call"` banner) & preset chips | Unset | Add `Test in 10s` + `10s/30s/1m/5m/15m/1h/1d` chips | Approved | User selected `A1` (`D7`): include in v1 |
| `D8` (0G) | OEM Battery & Sideloaded "Restricted Settings" Readiness Screen | Unset | Add Readiness checklist (`Required` vs `Optional`, `canUseFullScreenIntent()`, `READ_PHONE_STATE`, `POST_NOTIFICATIONS`) | Approved | User selected `A1` (`D8`): include in v1 |
| `D9` (0G) | Live countdown notification (`Call Now` direct Activity, `Skip Next`, `Stop Sequence`) | Unset | Add partitioned persistent chronometer shade controls synced with Room & AlarmManager | Approved | User selected `A1` (`D9`): include in v1 |
| `D10` (GSD) | GSD Workflow cadence (`config.json`) | Unset | `YOLO + Standard` (5 phases) | Approved | User selected `A1` (`D10`): 5-phase Standard roadmap |

---

## Step 0 System Audit, Reality Rows & Dream State

### 0A. Premise Challenge
- **Real Problem:** Reaching busy numbers, following up at exact times, or automating repeated scheduled calls on modern Android without manually watching the clock or tapping Redial.
- **Why Naive Approaches Fail:** Open-source GitHub schedulers (`AutoCallScheduler`, `autoredial-ce`) fail silently on Android 12–17 because in-memory timers die in Doze, silent `BroadcastReceiver` calls to `ACTION_CALL` fail Background Activity Launch (BAL), `shortService` dies at 3m, `phoneCall` FGS requires VoIP `MANAGE_OWN_CALLS`, `specialUse` without `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` crashes, dual-SIM phones stall on "Choose SIM" or blind index bugs, `CallLog` raw SQL breaks on formatting, and sideloaded APKs hit Restricted Settings.
- **Direct Solution:** Combine `AlarmManager.setAlarmClock()` (using API 34–36+ `setPendingIntentCreatorBackgroundActivityStartMode`) + paired external `+2s` `DispatchWatchdogReceiver` (`setExactAndAllowWhileIdle` -> FSI fallback) -> lockscreen `CallDispatchActivity` (API 27/26 guarded lockscreen flags, 3s Cancel Shield, `SavedStateHandle` timer) -> foreground-launched `specialUse` `CallMonitorService` (`sawOffhook`, `15s` watchdog, atomic `DIALING -> EVALUATING` claim) + `PhoneStateFallbackReceiver` (`!isMonitoringAttempt`, no `>5s` gap) + `CallLogHelper` (`Calls._ID` deduplication) + Room `2.8.5` + Readiness Wizard.

### 0B. Reality Rows (Tier 1 & Tier 2)
- `REALITY: premise-table pass Greenfield Android app (0 prior source files; local SDK android-37.0 & AGP 9.4.1 verified)` [PROJECT.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/PROJECT.md#L1-L45)
- `REALITY: already-done pass Git repo initialized; GSD config, PROJECT.md, research/*, REQUIREMENTS.md, ROADMAP.md updated` [ROADMAP.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/ROADMAP.md#L1-L40)
- `REALITY: surface-check pass All 14 v1 requirements mapped 1:1 across 5 phases (0 unmapped)` [REQUIREMENTS.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/REQUIREMENTS.md#L51-L73)
- `REALITY: binding-decisions pass D1-D10 explicitly resolved by user via ask_question` [CEO-PLAN.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/CEO-PLAN.md#L17-L34)
- `REALITY: numbers pass Verified local Gradle 9.6.0, AGP 9.4.1 (Kotlin 2.2.10), Compose BOM 2026.02.01, Material3 1.4.0, Room 2.8.5, Nav 2.10.2, KSP 2.3.15, Android SDK 37.0` [STACK.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/research/STACK.md#L1-L38)
- `REALITY: deferred-asks pass Deferred items V2-1..V2-4 explicitly recorded in TODOS.md` [TODOS.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/TODOS.md#L1-L38)
- `REALITY: pr-count pass Greenfield single-repo build across 5 sequential GSD phases` [ROADMAP.md](file:///C:/Users/TestUser/Documents/GitHub/ADialer/.planning/ROADMAP.md#L9-L17)

### 0C. Dream State Mapping
```text
CURRENT STATE                     THIS PLAN (v1.0 APK)                      12-MONTH IDEAL (v2+)
Empty ADialer repo         --->   Offline Kotlin/Compose M3 APK       --->  Optional ROLE_DIALER / InCallService
Zero calling logic                Exact AlarmClock + +2s Watchdog           Exact live pickup + auto-hangup
Zero UI or persistence            Dual-SIM + Deduped CallLog + Readiness    Weekday rules, Glance widget, Templates
```

### 0I. Temporal Interrogation
- **HOUR 1 (Foundations):** Implementer must know AGP `9.4.1` uses built-in Kotlin `2.2.10` (omit `org.jetbrains.kotlin.android` and `kapt`; use `ksp 2.3.15` with Configuration-Cache-safe `RoomSchemaArgProvider` `CommandLineArgumentProvider` and `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`). Set `signingConfig = signingConfigs.getByName("debug")` on release build type too so both APKs sideload cleanly. Keep `domain/` 100% pure Kotlin (`Clock`, `EmergencyNumberChecker`, `NumberComparator` injected via interfaces).
- **HOUR 2-3 (Core Logic):** Implementer will hit API 34/35/36+ BAL creator vs sender distinctions (`setPendingIntentCreatorBackgroundActivityStartMode` verified in `android-37.0\android.jar`!), API 26 vs 27 `setShowWhenLocked` (`NewApi`), and locked-screen `Keyguard` / OEM blocking. Solve with creator BAL opt-in + external `+2s` `DispatchWatchdogReceiver` (`CATEGORY_ALARM` FSI backup) + `15s` `OFFHOOK` timeout watchdog + `CallDispatchActivity` `SavedStateHandle` shield deadline across resizes/rotations + explicit `finish()` on terminal actions.
- **HOUR 4-5 (Integration):** Implementer will hit `CallMonitorService` vs `PhoneStateFallbackReceiver` dual-`IDLE` race, fast `<5s` hangup drops if a naive time guard is used, `CallLog` write delay + prior manual call contamination, API 26–29 Dual-SIM `iccId` vs API 30+ `getSubscriptionId()`, and Direct-Boot CE crashes. Solve via atomic Room `DIALING -> EVALUATING` lock, `!isMonitoringAttempt(attemptId)` fallback guard + `20s` `!isInCall()`-guarded fallback alarm on FGS failure, `placedAtMillis - 1_500L` + `matchedCallLogId` (`Calls._ID`) deduplication + `NumberComparator`, API-gated SIM matching, and `BOOT_COMPLETED` (delivered post-CE-unlock without `directBootAware`) with orphaned `DIALING`/`EVALUATING` sweep.
- **HOUR 6+ (Polish & Tests):** Implementer will need deterministic time-injected unit tests (`Clock`), coroutine concurrency race tests, `lintDebug` clean pass, partitioned Notification IDs, and an in-app 2-tab `ExecutionLogScreen` (`Copy Diagnostics`) + `"Test in 10s"` trigger (`N=1` default).
- **Effort Estimate (v1.0 full build):** Human team: ~12–16 days | CC + GSD: ~2.5–3.5 hours across 5 phases.

---

## Current Scope Summary (Pre-Section 1)
Mode: `SELECTIVE EXPANSION` (`D1`). Approved decisions: `D1`–`D10`. Deferred (`TODOS.md`): `DIAL-01` (`V2-1`), `SCHED-05` (`V2-2`), `UI-04` (`V2-3`), `DATA-01` (`V2-4`). Out of scope: Cloud backend, VoIP calling, Play Store policy cuts.

---

## Section 1: Architecture Review

### System Architecture Diagram
```text
+-----------------------------------------------------------------------------+
|                         UI LAYER (Compose M3 Expressive)                    |
| MainActivity (enableEdgeToEdge) -> SchedulesScreen / ScheduleEditorSheet /  |
|                            ReadinessScreen / ExecutionLogScreen             |
+-----------------------+-----------------------------------+-----------------+
                        |                                   |
                        v                                   v
+---------------------------------------+   +---------------------------------+
|        DATA LAYER (Room 2.8.5)        |   |    SCHEDULING & CONTROL LAYER   |
| - ScheduleEntity (indexed status/at)  |<->| - ScheduleEngine (@Transaction) |
| - CallAttemptEntity (claim & dedup id)|   | - ScheduleStateMachine (pure kt)|
| - DiagnosticLogEntity (500-row cap)   |   | - AlarmScheduler + Watchdog     |
+-----------------------+---------------+   +---+---------------+-------------+
                        ^                       |               ^
                        |                       v               |
                        |        +------------------------------+--+
                        |        |  SYSTEM TRIGGERS & RECEIVERS    |
                        |        | - BootAndPackageReceiver        |
                        |        | - DispatchWatchdogReceiver (+2s)|
                        |        | - ShadeActionReceiver (goAsync) |
                        |        | - PhoneStateFallbackReceiver    |
                        |        +--------------+------------------+
                        |                       |
                        v                       v
+-----------------------------------------------------------------------------+
|                    FOREGROUND EXECUTION & TELEPHONY LAYER                   |
| CallDispatchActivity (exported=false, singleTop, isolated taskAffinity,     |
|   SDK_INT>=27 lockscreen flags, onNewIntent same/cross guard, finish())     |
|   -> 3s Cancel Shield + Chime -> starts CallMonitorService (specialUse)     |
|   -> CallPlacer -> TelecomManager.placeCall (CAPABILITY_SIM_SUBSCRIPTION)   |
| CallMonitorService -> TelephonyCallback (sawOffhook + 15s watchdog) ->      |
|   AudioManager speakerphone (best-effort) -> atomic EVALUATING -> CallLog   |
+-----------------------------------------------------------------------------+
```

### Canonical Room Schema (`version = 1`, `exportSchema = true`)

| Table | Columns & Types | Keys / Indices / Retention |
|---|---|---|
| **`schedules`** | `id: Long` (PK autoGenerate), `contactName: String?`, `phoneNumberRaw: String`, `phoneNumberNormalized: String`, `startAtMillis: Long`, `nextTriggerAtMillis: Long?`, `zoneId: String`, `totalCalls: Int`, `completedCalls: Int` (consumed count `0..N`), `intervalMillis: Long`, `stopIfAnswered: Boolean`, `simSlotIndex: Int?` (`null`=default), `subscriptionId: Int?` (`null`=default), `chimeEnabled: Boolean`, `speakerphoneEnabled: Boolean`, `cancelShieldSeconds: Int` (`3` or `0`), `status: ScheduleStatus` (`ACTIVE, PAUSED, ATTENTION_NEEDED, COMPLETED_ALL, COMPLETED_ANSWERED, CANCELLED`), `lastError: String?`, `createdAtMillis: Long`, `updatedAtMillis: Long` | `@Index(value = ["status", "nextTriggerAtMillis"])`. User "Delete" from History deletes row (CASCADE attempts); "Delete/Stop" on active schedule soft-transitions to `CANCELLED` (preserving logs) unless explicitly cleared via "Clear History". |
| **`call_attempts`** | `id: Long` (PK autoGenerate), `scheduleId: Long` (FK -> `schedules.id` `ON DELETE CASCADE`), `attemptNumber: Int` (`1..N`), `scheduledAtMillis: Long`, `triggeredAtMillis: Long?`, `placedAtMillis: Long?`, `endedAtMillis: Long?`, `durationSeconds: Long?`, `matchedCallLogId: Long?`, `busyDeferralCount: Int` (`0..5`), `outcome: CallAttemptOutcome` (`PENDING, DIALING, EVALUATING, ANSWERED_LIKELY, UNANSWERED_OR_BUSY, UNKNOWN_CALL_LOG, SKIPPED, CANCELLED_BY_USER, FAILED_BUSY_LINE, FAILED_TELECOM, FAILED_PERMISSION`), `errorDetail: String?` | `@Index(value = ["scheduleId", "attemptNumber"])`, `@Index(value = ["matchedCallLogId"])` for `Calls._ID` deduplication across all attempts. |
| **`diagnostic_logs`** | `id: Long` (PK autoGenerate), `timestampMillis: Long`, `scheduleId: Long?`, `attemptNumber: Int?`, `category: String`, `message: String` (phone numbers masked) | `@Index(value = ["timestampMillis"])`. `@Transaction` insert runs `DELETE FROM diagnostic_logs WHERE id NOT IN (SELECT id FROM diagnostic_logs ORDER BY timestampMillis DESC LIMIT 500)`. |

### Canonical AndroidManifest Permissions & Components Contract

| Component / Permission | Exact Configuration & Guard |
|---|---|
| **App Attributes** | `android:allowBackup="false"`, `android:enableOnBackInvokedCallback="true"` (NO `directBootAware` — CE storage accessed strictly after unlock) |
| **Required Permissions** | `CALL_PHONE`, `READ_PHONE_STATE`, `SCHEDULE_EXACT_ALARM` (ONLY — no `USE_EXACT_ALARM`), `POST_NOTIFICATIONS` (API 33+), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `MODIFY_AUDIO_SETTINGS`, `VIBRATE` |
| **Optional / Special Permissions** | `READ_CONTACTS` (Contacts Picker lookup), `READ_CALL_LOG` (Hybrid `stopIfAnswered`), `USE_FULL_SCREEN_INTENT` (`canUseFullScreenIntent()` API 34+), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW` (OEM pop-up boost) |
| **`MainActivity`** | `exported="true"`, `MAIN/LAUNCHER`, `enableEdgeToEdge()` |
| **`CallDispatchActivity`** | `exported="false"`, `taskAffinity=""`, `excludeFromRecents="true"`, `launchMode="singleTop"`, `showOnLockScreen="true"`, `turnScreenOn="true"`, `SDK_INT >= 27` `setShowWhenLocked`/`setTurnScreenOn` with API 26 `WindowManager.LayoutParams` fallback |
| **`CallMonitorService`** | `exported="false"`, `foregroundServiceType="specialUse"`, mandatory `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Monitors active scheduled cellular call completion to trigger recurring follow-up calls" />` |
| **`BootAndPackageReceiver`** | `exported="true"`, intent filter allowlist: `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (no `directBootAware`, so `BOOT_COMPLETED` fires strictly post-CE-unlock) |
| **`DispatchWatchdogReceiver`** | `exported="false"` (`T0 + 2_000L` FSI fallback if Attempt `#k` is `PENDING`; or `placedAt + 20_000L` fallback if `startMonitor()` failed — checks `!TelecomManager.isInCall()`, re-deferring `+20s` if a real call is still active!) |
| **`ShadeActionReceiver`** | `exported="false"` (handles `ACTION_SKIP_NEXT` and `ACTION_STOP_SEQUENCE` only; `Call Now` is a direct `PendingIntent.getActivity` to avoid API 31+ notification trampoline) |
| **`PhoneStateFallbackReceiver`** | `exported="true"`, `READ_PHONE_STATE` action `android.intent.action.PHONE_STATE` (executes whenever `outcome == DIALING` and `!CallMonitorService.isMonitoringAttempt(attemptId)`) |

### Notification ID Partitioning & PendingIntent Namespacing
- **Notification IDs (zero collision):**
  - Persistent Schedule Countdown (`NotificationCompat` chronometer): `scheduleId.toInt()` (`1..899_999`)
  - `CallMonitorService` Foreground Service: fixed `900_001`
  - `DispatchWatchdogReceiver` FSI Fallback Alert: `1_000_000 + scheduleId.toInt()`
  - `ATTENTION_NEEDED` / Error Notification: `2_000_000 + scheduleId.toInt()`
- **PendingIntent Namespacing:** Each `PendingIntent` uses `Uri.parse("adialer://schedule/$scheduleId/$kind")` and `requestCode = scheduleId.toInt() * 10 + kindOffset` (`1=AlarmClock`, `2=Watchdog`, `3=ShowMain`, `4=ShadeCallNow`, `5=ShadeSkip`, `6=ShadeStop`, `7=FallbackTimeout`).

### Behavioral Contracts (Explicit Unambiguous Rules)
1. **Outcome Accounting (`completedCalls` & `nextAttempt`):**
   - `ANSWERED_LIKELY` (`duration > 0`): increments `completedCalls`; if `stopIfAnswered == true` -> `COMPLETED_ANSWERED`; else schedules `k+1` (or `COMPLETED_ALL`).
   - `UNANSWERED_OR_BUSY` (`duration == 0`), `UNKNOWN_CALL_LOG`, `SKIPPED`, `FAILED_TELECOM`, `FAILED_BUSY_LINE` (`busyDeferralCount >= 5`): increments `completedCalls` (`attempt k` consumed — `Skip` NEVER extends `N`); schedules `k+1` if `k < N`, else `COMPLETED_ALL`.
   - `CANCELLED_BY_USER` (`Stop Sequence` from shield or shade): stops sequence immediately, marks schedule `CANCELLED`, cancels alarms & countdown notification.
   - `FAILED_PERMISSION`: marks schedule `ATTENTION_NEEDED`, pauses without losing remaining count, awaits user fix + Resume.
2. **Cancel Shield `0s`, Back-Press Lock, `onNewIntent()`, & Activity Lifecycle:**
   - `cancelShieldSeconds == 0`: `CallDispatchActivity` opens, plays optional 300ms cue if chime enabled, skips 3s wait, cancels `AlarmClock` (`kind=1`) & `Watchdog` (`kind=2`), claims `DIALING`, starts `CallMonitorService`, calls `placeCall()`, and calls `finish()`.
   - **System Back Guard (`enableOnBackInvokedCallback="true"`):** `CallDispatchActivity` disables accidental swipe-back (`BackHandler(enabled = true)` consumes Back during active shield) so user must tap explicit `[Call Now]`, `[Skip This]`, or `[Stop Sequence]` without stranding `PENDING` attempts with cancelled alarms.
   - `onNewIntent()` collision rule: If `incomingScheduleId == currentScheduleId`, apply `EXTRA_SKIP_SHIELD` immediately if set, otherwise ignore duplicate; ONLY defer `+30s` when `incomingScheduleId != currentScheduleId`.
   - Every terminal branch (`Call Placed`, `Skip`, `Stop`, `Deferred`, `Permission Error`) calls `finish()` so `Attempt k+1` always gets a clean `SavedStateHandle`.
3. **TimePicker Grace, Edit, Pause/Resume & Reboot Rules:**
   - **TimePicker Minute-Boundary Grace:** Default editor time = `now + 2m`. Saving allows `selectedAt >= now - 59_999L` when matching current wall-clock minute (`clamping triggerAt = maxOf(selectedAt, now + 2_000L)`); anything earlier is rejected inline.
   - **Resume (`PAUSED` / `ATTENTION_NEEDED` -> `ACTIVE`):** Re-checks permissions; if `nextTriggerAtMillis <= now`, schedules `now + 2_000L` (or next future grid slot for `>= 15m` with user toggle).
   - **Edit Active Schedule:** Blocked/disabled while an attempt is `DIALING`/`EVALUATING`. Editable `N` enforces **`N >= completedCalls + 1`** while `ACTIVE` (if user wants to end now, they tap Stop). Saving cancels pending alarms, updates fields, and re-arms inside one `@Transaction`.
   - **Reboot Re-Hydration (`BootAndPackageReceiver`):**
     1. First sweep any `ACTIVE` schedule whose latest attempt is orphaned in `DIALING` or `EVALUATING` (one-shot `CallLog` lookup if `placedAtMillis != null`, else `UNKNOWN_CALL_LOG` / `FAILED_TELECOM`) via `ScheduleEngine.finishEvaluation()`.
     2. Then re-arm remaining `ACTIVE` schedules: overdue `<= 10m` stagger as `now + 10_000L + idx * 15_000L`; overdue `> 10m` advance `>= 15m` `zoneId` grid to next future slot OR mark `ATTENTION_NEEDED` (`Missed while powered off`) for `< 15m` cadences.

### Data Flow, State Machine & 3-Way Concurrency Proof

#### Four-Path Flow (`Schedule Creation -> Alarm -> Dial -> Monitor -> Next`)
```text
[HAPPY PATH]
Contact+Date/Time+N+Interval -> PhoneValidator -> Room TX (Schedule + Attempt #1 PENDING)
  -> AlarmScheduler.setAlarmClock(T0) + Watchdog(T0+2s) + Persistent Chronometer Notif(id=scheduleId)
  -> CallDispatchActivity.onCreate() cancels AlarmClock+Watchdog -> 3s Shield + Chime
  -> ScheduleEngine.claimForDialing(att1) -> starts CallMonitorService(specialUse, id=900_001)
  -> CallPlacer.placeCall(SIM) -> TelephonyCallback: sawOffhook=true -> IDLE
  -> atomic claimForEvaluation(att1) [DIALING->EVALUATING] -> CallLogHelper(placedAt-1.5s, _ID dedup)
  -> finishEvaluation() -> stopIfAnswered? COMPLETED_ANSWERED : nextTriggerAt -> Attempt k+1
  -> CallDispatchActivity calls finish() right after Call Placed / Skip / Stop / Defer

[NIL / MISSING PATH]
Contact name null / SIM handle null / CallLog cursor empty or READ_CALL_LOG denied
  -> name defaults to formatted number; SIM defaults to system default; CallLog -> UNKNOWN_CALL_LOG.

[EMPTY / ZERO PATH]
Blank number / N<1 / interval<=0 / 0 active SIMs / Empty schedule list
  -> Editor blocks Save inline; 0 SIMs -> FAILED_TELECOM + Error notif(id=2M+sid); Dashboard M3 Empty CTA.

[ERROR PATH]
CALL_PHONE / EXACT_ALARM / READ_PHONE_STATE revoked / Line Busy (TelecomManager.isInCall())
  -> Busy line: cap 5 deferrals (+30s/+60s), then FAILED_BUSY_LINE;
  -> Missing permission: status = ATTENTION_NEEDED + Error notif deep-link to ReadinessScreen.
```

#### 3-Way Async Ordering Proof (`CallMonitorService` vs `PhoneStateFallbackReceiver` vs `User Shade Stop`)
```text
Invariant: At most ONE consumer evaluates CallLog & advances Attempt #k, and NO alarm is ever
scheduled once Schedule.status != ACTIVE.

Time | CallMonitorService          | PhoneStateFallbackReceiver    | ShadeActionReceiver (Stop)  | Room DB State
-----+-----------------------------+-------------------------------+-----------------------------+-----------------------------
t1   | TelephonyCallback -> IDLE   | PHONE_STATE -> IDLE arrives   |                             | att1=DIALING, sch=ACTIVE
t2   | claimForEvaluation(att1)=1  | checks isMonitoringAttempt?   |                             | att1=EVALUATING
t3   |                             | true (or claim returns 0!)    |                             | Fallback exits immediately!
t4   | polls CallLog (5s max)...   |                               | stopSequence(sch1) runs!    | sch=CANCELLED, alarm cancel
t5   | finishEvaluation(att1, 0s)  |                               |                             | WHERE sch.status='ACTIVE'->0
     |                             |                               |                             | att2 NOT created/armed!

Fast-Hangup FGS-Failure Case (<5s call when startMonitor() failed):
  - CallMonitorService.isMonitoringAttempt(att1) is false;
  - PhoneStateFallbackReceiver claims claimForEvaluation(att1)==1 immediately at elapsed >= 0ms!
  - If placeCall() stalled completely with no IDLE broadcast, 20s FallbackTimeout alarm fires (if !TelecomManager.isInCall() -> evaluates/fails; if still in call -> re-defers +20s)!
```

### Coupling, Scaling, Single Points of Failure & Rollback
- **Coupling:** Strict acyclic flow (`ui -> scheduler/telephony -> data`). Pure Kotlin `domain/` (`ScheduleStateMachine`, `IntervalPolicy`, `PhoneValidator`, `CallLogMatcher`) has zero `android.*` imports (`Clock`, `EmergencyNumberChecker`, `NumberComparator` injected via interfaces).
- **Scaling:** Room indices + 1 pending `AlarmClock` per active schedule + 500-row diagnostic log trim.
- **Rollback:** Versioned Room `app/schemas/` + `allowBackup="false"`.

---

## Section 2: Error & Rescue Map (18 Paths, 0 Gaps)

| Method / Codepath | What Can Go Wrong | Exception / Failure Class | Rescued? | Rescue Action | User Sees |
|---|---|---|---|---|---|
| `AlarmScheduler.schedule()` | Exact alarm revoked (API 31+) | `SecurityException` | Y | Mark `ATTENTION_NEEDED`, log diagnostic, notify Readiness (`2M+sid`) | `"Grant Exact Alarm permission"` |
| `AlarmScheduler.schedule()` | Timestamp within past minute boundary | Drift (`triggerAt <= now`) | Y | Minute-boundary grace (`>= now - 59_999L`) clamps to `now + 2_000L` | Seamless 2s trigger |
| `DispatchWatchdogReceiver` | BAL/OEM blocked `CallDispatchActivity` | Attempt still `PENDING` at `T0+2s` | Y | Post high-priority `CATEGORY_ALARM` FSI / `Call Now` notif (`1M+sid`) | Lockscreen alert + `[Call Now]` |
| `CallDispatchActivity.onCreate()` | `CALL_PHONE` revoked before trigger | `SecurityException` | Y | Mark `ATTENTION_NEEDED`, cancel shield, notify (`2M+sid`), `finish()` | `"Call permission required"` |
| `CallDispatchActivity.onCreate()` | `READ_PHONE_STATE` revoked | `SecurityException` | Y | Mark `ATTENTION_NEEDED` / degrade `isInCall` check safely | `"Phone state permission required"` |
| `CallDispatchActivity.onCreate()` | Line already busy (`TelecomManager.isInCall()`) | Active call conflict | Y | Defer `+30s/+60s` up to `maxBusyDeferrals = 5`; after 5 -> `FAILED_BUSY_LINE`, `finish()` | `"Line busy - retrying in 30s (1/5)"` |
| `CallDispatchActivity.onNewIntent()` | 2nd schedule fires while shield open | Cross-schedule collision | Y | If same `scheduleId`: honor `EXTRA_SKIP_SHIELD` / ignore dup; else defer `+30s` | Toast/log; zero dropped alarm |
| `CallPlacer.resolveAccount()` | Bound SIM removed/disabled or API 26–29 `iccId` difference | `SecurityException`, missing SIM | Y | Match `CAPABILITY_SIM_SUBSCRIPTION` + API 30+ `getSubscriptionId` / API 26–29 `subId`+`iccId`; if absent -> `FAILED_TELECOM` | `"Bound SIM unavailable"` |
| `CallPlacer.placeCall()` | `placeCall` throws or no SIM active | `SecurityException`, `IllegalStateException`, `ActivityNotFoundException` | Y | Single fallback to `ACTION_CALL`; if fails -> `FAILED_TELECOM` | `"Call failed - check SIM/carrier"` |
| `CallDispatchActivity.startMonitor()` | FGS launch blocked (`SDK_INT >= 34` / OEM) | `ForegroundServiceStartNotAllowedException`, `SecurityException`, `MissingForegroundServiceTypeException` | Y | Log diagnostic; `PhoneStateFallbackReceiver` (`!isMonitoringAttempt`) + `!isInCall()`-guarded `20s` fallback alarm take over | Call dials; monitoring continues |
| `CallMonitorService` | Locked Keyguard / SIM dialog prevents `OFFHOOK` | `15s` `OFFHOOK` timeout | Y | Watchdog fires at 15s -> `FAILED_TELECOM`, clears speaker, `stopSelf()` | `"Call failed to start (lockscreen/SIM)"` |
| `AudioManager.setCommunicationDevice()` | OEM denies speaker routing or returns `false` | `SecurityException`, `IllegalArgumentException`, `false` return | Y | Log diagnostic when false/exception; clear on `IDLE`; never abort call | Audio stays on default route |
| `CallLogHelper.queryRecentOutgoing()` | `READ_CALL_LOG` denied or SQL error | `SecurityException`, `SQLiteException`, `NullPointerException` | Y | Return `UNKNOWN_CALL_LOG`, warn in notification & continue safely | `"Answer check skipped (permission)"` |
| `ScheduleEngine.saveSchedule()` | Disk full / DB transaction error | `SQLiteFullException`, `SQLiteException` | Y | Roll back TX, arm zero alarms, surface snackbar error | `"Could not save schedule"` |
| `NotificationManager` | `POST_NOTIFICATIONS` (API 33+) or `canUseFullScreenIntent()` (API 34+) denied | `SecurityException` / silent drop | Y | Degrade safely without crash; Readiness pill warns on dashboard | Readiness pill `"Notifications/FSI disabled"` |
| `ShadeActionReceiver.onReceive()` | Tapped on stale deleted/completed schedule | Null schedule / non-active status | Y | Dismiss stale notification cleanly, log info, no-op | Stale notification clears |
| `BootAndPackageReceiver.onReceive()` | Orphaned `DIALING`/`EVALUATING` attempts post-crash | Stale non-PENDING attempt | Y | Sweep & evaluate orphaned attempts via `finishEvaluation()` before re-arming pending alarms | Sequence resumes cleanly post-reboot |
| `SettingsLauncher.open()` | Missing OEM-specific Settings activity | `ActivityNotFoundException` | Y | Fallback to `ACTION_APPLICATION_DETAILS_SETTINGS` | App Info settings opens |

---

## Section 3: Security & Threat Model
- **Exported Component Hardening:** `CallDispatchActivity`, `CallMonitorService`, `DispatchWatchdogReceiver`, `ShadeActionReceiver` ALL `android:exported="false"`. `BootAndPackageReceiver` & `PhoneStateFallbackReceiver` enforce strict `intent.action` allowlists and ignore external untrusted extras.
- **Emergency Number Protection:** Injected `EmergencyNumberChecker` (`SDK_INT >= 29` `TelephonyManager.isEmergencyNumber` in `try/catch`, API `26–28` `PhoneNumberUtils.isEmergencyNumber`, plus static fallback set `911, 112, 999, 100, 101, 102, 108, 000, 110, 119`).
- **SQL Injection & PII:** All `CallLog` / `Contacts` queries strictly parameterized (`selectionArgs`). Logcat & `Copy Diagnostics` mask middle phone digits (`+91 ••••••3210`). `android:allowBackup="false"`.
- **PendingIntent Safety:** Every `PendingIntent` uses `FLAG_IMMUTABLE`, explicit component `Intent`, and unique `adialer://schedule/{id}/{kind}` URI + `requestCode`.

---

## Section 4: Data Flow & Interaction Edge Cases

| Interaction | Edge Case | Handled? | How? |
|---|---|---|---|
| **Save Schedule** | Double-tap or past current minute (`HH:mm:45`) | Y | `isSaving` lock; minute-boundary grace (`>= now - 59_999L` -> clamp `now + 2_000L`) |
| **Test in 10s** | Empty dashboard (no number) or `N=5` in editor | Y | Dashboard opens editor (`N=1`, `"Places real call"`); editor sets `+10s` & `N=1` default |
| **3s Cancel Shield** | Foldable unfold / rotation / `Call Now` vs `0s` race / `Attempt k+1` reuse | Y | `shieldDeadlineElapsedRealtimeMs` + `chimePlayed` in `SavedStateHandle`; Room `claimForDialing`; `finish()` on completion |
| **Busy Line** | Line stays busy for 45 minutes | Y | `maxBusyDeferrals = 5` (`30s/60s` backoff), then `FAILED_BUSY_LINE` and advance/stop |
| **Edit Active Schedule** | Editing while `DIALING` or setting `N <= completedCalls` | Y | Edit blocked while `DIALING`/`EVALUATING`; min `N` clamped `>= completedCalls + 1` |
| **Reboot / Timezone** | Crash mid-dial or offline for 2 days or flying across timezones | Y | Sweep orphaned `DIALING`/`EVALUATING` first; `<=10m` staggered `+10s+idx*15s`; `>10m` advances `zoneId` `>=15m` grid or marks `ATTENTION_NEEDED` |
| **CallLog Contamination** | Prior manual call ended 4s before scheduled dial | Y | Query `DATE >= placedAtMillis - 1_500L` AND exclude `matchedCallLogId` (`Calls._ID`) already claimed |

---

## Section 5: Code Quality Review
- Pure Kotlin `domain/` (`ScheduleStateMachine`, `IntervalPolicy`, `PhoneValidator`, `CallLogMatcher`) with `Clock`, `EmergencyNumberChecker`, & `NumberComparator` interfaces (zero `android.*` imports).
- Manual `AppContainer` DI; no `GlobalScope`, `AsyncTask`, or `Timer`; `goAsync()` guarded with `withTimeout(8_000L)`.
- All methods <= 5 branches; small helper extractions (`resolveSimPhoneAccount`, `evaluateCallLogMatch`, `buildChronometerNotification`).

---

## Section 6: Test Review (Pyramid, Assertions & Chaos Check)

```text
                  /\
                 /  \   Real-Device Sideload APK + 10s Test Smoke Checklist
                /----\
               / Room \  In-Memory Room DAO / Transaction / Claim Tests
              /--------\
             / JVM Unit \  PhoneValidator, IntervalPolicy (DST), StateMachine,
            /____________\ CallLogMatcher (_ID dedup), 3-Way Concurrency & Boot Sweep
```

- **Observable Assertions (`no_claim` discipline):**
  1. `PhoneValidatorTest`: valid/international/short normalization; emergency rejection via fake `EmergencyNumberChecker`; `no_claim=real TelephonyManager mocked`.
  2. `IntervalPolicyTest`: `<15m` cooldown from `callEndedAt`, `>=15m` DST `zoneId` grid stepping past `callEndedAt + 10s`, reboot stagger; `no_claim=deterministic Clock`.
  3. `ScheduleStateMachineTest`: all 11 `CallAttemptOutcome` paths (`Skip` consumes `k`, `Stop` cancels, `stopIfAnswered` on `duration > 0`, `maxBusyDeferrals = 5`, `FAILED_PERMISSION -> ATTENTION_NEEDED`, orphaned `DIALING`/`EVALUATING` boot recovery); `no_claim=in-memory fake repo`.
  4. `CallLogMatcherTest`: rejects `DATE < placedAtMillis - 1_500L`, excludes previously matched `Calls._ID`, uses fake `NumberComparator`; `no_claim=mocked rows, not OEM provider`.
  5. `ConcurrencyRaceTest`: exercises `CallMonitorService` vs `PhoneStateFallbackReceiver` vs `Shade Stop` under suspended coroutines + fast `<5s` FGS-failed fallback verifying **zero double-advances and zero alarms after `CANCELLED`**; `no_claim=simulated coroutine suspension`.
  6. `ADialerDatabaseTest`: Room `2.8.5` schema migration/export + `claimForDialing` + `claimForEvaluation` + `finishEvaluation` + 500-row log trim (`no_claim=in-memory SQLite`).

---

## Section 7: Performance Review
- 3 Room indices; 1 active `AlarmClock` per active schedule; 500-row `@Transaction` diagnostic cap; `CallMonitorService` self-terminates immediately after `CallLog` check (or `15s` `OFFHOOK` watchdog); UI ticker runs only while `STARTED` and `activeCount > 0`.

## Section 8: Observability & Debuggability Review
- Two-tab `ExecutionLogScreen` (`Call Attempts` + `Diagnostic Traces`) + `Copy Diagnostics` button (masked phone numbers) for zero-ADB troubleshooting.

## Section 9: Deployment & Rollout Review
- Signed `app-debug.apk` & debug-signed `app-release.apk` (personal sideload ready); Room `app/schemas/` versioned; post-install 10s live test runbook.

## Section 10: Long-Term Trajectory Review
- Reversibility: **4 / 5** — `domain/` and Room schemas evolve cleanly toward `DIAL-01` (`ROLE_DIALER`), `SCHED-05` (weekday masks), `UI-04` (Glance widget), and `DATA-01` (templates).

## Section 11: Design & UX Review
- Edge-to-edge (`enableEdgeToEdge()`) Compose Material 3 Expressive (`1.4.0`) + Dynamic Color (`minSdk 26` fallback palette).
- Dashboard chips: `Dialing`, `Waiting`, `Paused`, `Attention Needed`, `History`.
- State coverage (`Loading`, `Empty`, `Error`, `Success`, `Partial`) mapped across `SchedulesScreen`, `ScheduleEditorSheet`, `ReadinessScreen` (`Required` vs `Optional` permissions + 3-dot Restricted Settings guide), `ExecutionLogScreen`, and `CallDispatchActivity` (`48dp` min touch targets, TalkBack descriptions).

---

## NOT in Scope / What Already Exists / Dream State Delta
- **Deferred (`TODOS.md`):** `DIAL-01` (`V2-1`), `SCHED-05` (`V2-2`), `UI-04` (`V2-3`), `DATA-01` (`V2-4`).
- **Excluded:** Cloud sync, VoIP audio, Play Store policy cuts.
- **Already Exists:** Git repo + GSD `.planning/` + local Android Studio `2026.2.1` / AGP `9.4.1` / Gradle `9.6.0` / SDK `37.0`.

---

## Implementation Tasks
- [ ] **T1 (P1, human: ~4h / CC: ~20min)** — `Phase 1: Build & Schema` — Gradle `9.6.0`, AGP `9.4.1` (Kotlin `2.2.10`), KSP `2.3.15` (Configuration-Cache-safe `RoomSchemaArgProvider`), `JvmTarget.JVM_17`, signed debug/release configs, Manifest permissions/properties (no `directBootAware`), Room `2.8.5` schema & atomic DAOs.
- [ ] **T2 (P1, human: ~5h / CC: ~20min)** — `Phase 1: Domain & Math` — Pure-Kotlin `PhoneValidator` (`EmergencyNumberChecker`), `IntervalPolicy` (`zoneId` DST grid + `<15m` cooldown), `ScheduleStateMachine` (all 11 outcomes, `maxBusyDeferrals=5`, boot sweep), `CallLogMatcher` (`NumberComparator`, `_ID` dedup) + JVM unit tests.
- [ ] **T3 (P1, human: ~6h / CC: ~25min)** — `Phase 2: AlarmClock & Dispatch` — `AlarmScheduler` (API 34/35/36+ creator BAL + namespaced `PendingIntent`s), `+2s` `DispatchWatchdogReceiver`, `CallDispatchActivity` (`SDK_INT >= 27` lockscreen fallback, `SavedStateHandle` shield deadline, Back-press lock during 3s shield, `onNewIntent` same/cross guard, `finish()`, chime, busy deferral), `CallPlacer` (`CAPABILITY_SIM_SUBSCRIPTION`, API 30+ `getSubscriptionId` / API 26–29 `subId`+`iccId`), `BootAndPackageReceiver` (`BOOT_COMPLETED` post-unlock / orphan sweep / stagger).
- [ ] **T4 (P1, human: ~6h / CC: ~25min)** — `Phase 3: Monitor & Shade` — `CallMonitorService` (`specialUse` + `SDK_INT >= 34` gate + `sawOffhook` + `15s` `OFFHOOK` watchdog + `isMonitoringAttempt` + speakerphone/reset), `PhoneStateFallbackReceiver` (no `>5s` delay + `!isInCall()`-guarded `20s` fallback alarm on FGS error), `CallLogHelper` (parameterized `_ID` dedup + `AndroidNumberComparator`), `ScheduleEngine` (atomic `DIALING -> EVALUATING -> FINAL`), partitioned chronometer notification + trampoline-free `Call Now` / `Skip Next` / `Stop` + coroutine concurrency tests.
- [ ] **T5 (P1, human: ~8h / CC: ~35min)** — `Phase 4: Compose M3 UI` — Edge-to-edge `SchedulesScreen`, `ScheduleEditorSheet` (Contacts picker, M3 Date/Time pickers with minute grace, `Test in 10s` `N=1` real-call banner, voicemail note), `ReadinessScreen` (Required vs Optional, `canUseFullScreenIntent()`, OEM + 3-dot Restricted Settings), 2-tab `ExecutionLogScreen` (`Copy Diagnostics`).
- [ ] **T6 (P1, human: ~3h / CC: ~15min)** — `Phase 5: Verify & Package` — Full unit/Room tests, `lintDebug`, signed `assembleDebug` + `assembleRelease` APKs, sideload + 10s test smoke guide.

---

## Completion Summary

```text
  +====================================================================+
  |            MEGA PLAN REVIEW — COMPLETION SUMMARY                   |
  +====================================================================+
  | Mode selected        | SELECTIVE EXPANSION                         |
  | System Audit         | Greenfield repo; AGP 9.4.1 / SDK 37 verified|
  | Step 0               | D1-D10 approved; 5 cherry-picks accepted    |
  | Section 1  (Arch)    | 0 blocking issues; schema/manifest/IDs fixed |
  | Section 2  (Errors)  | 18 error paths mapped, 0 GAPS               |
  | Section 3  (Security)| 5 threats mitigated (exported=false, SQL)   |
  | Section 4  (Data/UX) | 7 edge cases + 3-way race + fast hangup fix |
  | Section 5  (Quality) | Pure domain + AppContainer + complexity cap |
  | Section 6  (Tests)   | Pyramid + 6 suites + concurrency race proof |
  | Section 7  (Perf)    | 3 Room indices, 500-row cap, 15s watchdog   |
  | Section 8  (Observ)  | 2-tab Execution & Diagnostic Log + Copy     |
  | Section 9  (Deploy)  | Signed debug/release APKs + schema provider |
  | Section 10 (Future)  | Reversibility: 4/5, 4 deferred TODOs        |
  | Section 11 (Design)  | M3 Expressive + edge-to-edge + 4 screens    |
  +--------------------------------------------------------------------+
  | NOT in scope         | written (4 deferred, 3 excluded)            |
  | What already exists  | written                                     |
  | Dream state delta    | written                                     |
  | Error/rescue registry| 18 rows, 0 CRITICAL GAPS                    |
  | Failure modes        | 18 total, 0 CRITICAL GAPS                   |
  | TODOS.md updates     | 4 items written (DIAL-01, SCHED-05, UI-04, DATA-01)|
  | Scope proposals      | 5 proposed, 5 accepted                      |
  | CEO plan             | written (.planning/CEO-PLAN.md)             |
  | Outside voice        | 3 adversarial review rounds integrated      |
  | Lake Score           | 2/2 (D2, D3 chose high-coverage options)    |
  | Diagrams produced    | 6 (Arch, DataFlow, State, 3-Way Race, UI, Test)|
  | Stale diagrams found | 0                                           |
  | Unresolved decisions | 0                                           |
  | Reality rows         | 7/7 rows pass, 0 unverified                 |
  +====================================================================+
```

## GSTACK REVIEW REPORT

| Review | Trigger | Why | Runs | Status | Findings |
|--------|---------|-----|------|--------|----------|
| CEO Review | `/plan-ceo-review` | Scope & strategy | 3 | CLEAR | 5 proposals accepted; Round 1 & Round 2 findings resolved |
| Outside Review | Subagent adversarial review | Independent 2nd opinion | 3 | CLEAR | Rounds 1-3 findings verified and resolved |
| Eng Review | Sections 1-10 | Architecture & tests | 3 | CLEAR | 0 critical/high gaps remaining |
| Design Review | Section 11 | UI/UX states & M3 | 3 | CLEAR | 4-screen state matrix + edge-to-edge verified |
| DX Review | `/plan-devex-review` | Developer experience | 0 | SKIPPED | Covered via 10s Test trigger & Readiness screen |

- **OUTSIDE COVERAGE:** Independent adversarial subagent verification ran across Rounds 1, 2, and 3 (`6/10 -> 7/10 -> 8/10 -> all findings resolved`).
- **VERDICT:** CEO + ENG + DESIGN + OUTSIDE REVIEW CLEARED — ready for user approval and Phase 1 execution.

NO UNRESOLVED DECISIONS
