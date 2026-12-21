# MASTER PLAN: ADialer v2.0 (Final Verified Spec)

**Branch:** `master` | **Mode:** `SELECTIVE EXPANSION` | **Depth:** `implementation-ready`
**Source Scope:** User updates 1–7 + CEO Review Decisions `D1`–`D10` (`D1`–`D9` accepted, `D10` skipped)

---

## Decision Ledger

| ID and owner | Contract and evidence | Current | Proposed | Status | Exact approval and scope |
|---|---|---|---|---|---|
| `D1` (Step 0E) | Review mode & GSD execution posture | v1.0.0 Calls-only app | `SELECTIVE EXPANSION` + GSD YOLO (5 phases) | approved | `A1` in `ask_question` (`D1`) |
| `D2` (Step 0A) | Message scheduling engine (`#3`) | Calls only via `CallPlacer` | Offline Dual-SIM Carrier SMS via `SmsManager` (`createForSubscriptionId` / `<S` fallback) | approved | `A2` in `ask_question` (`D2`) |
| `D3` (Step 0A) | Testing logs visibility (`#7`) | `Diagnostic Traces` tab always visible (`ExecutionLogScreen.kt:113-118`) | Hide `Diagnostic Traces` behind Settings toggle | approved | `A3` in `ask_question` (`D3`) |
| `D4` (Step 0A) | Repeat task UX (`#4`) | No repeat; Edit hidden on terminal cards (`SchedulesScreen.kt:559-563`) | `"Repeat Last"` banner + per-card `"Repeat"` pre-filling unified editor | approved | `A4` in `ask_question` (`D4`) |
| `D5` (Step 0A) | Settings scope (`#1`, `#2`) | No Settings screen (`MainActivity.kt:26-30`); `isSystemInDarkTheme()` only (`Theme.kt:46`) | Appearance + Task Defaults (`0s/3s/5s` shield) + Snippets + Readiness + App Version + Dev Mode | approved | `A5` in `ask_question` (`D5`) |
| `D6` (Step 0G) | Silent SMS dispatch + receipts + shade | N/A | Silent `SmsDispatchCoordinator`, `SMS_SENT`/`SMS_DELIVERED` receipts, `Send Now` broadcast/`Skip`/`Stop` shade, `CHANNEL_SMS_RESULTS` | approved | `A1` in cherry-pick round (`D6`) |
| `D7` (Step 0G) | Unified editor + quick chips + counter | Call-only `ScheduleEditorSheet.kt` | Single `Call \| Message` sheet (`ScheduleDraft`), `+1m/+5m/+15m/+1h` exact-second chips, GSM-7/Unicode counter | approved | `A2` in cherry-pick round (`D7`) |
| `D8` (Step 0G) | Quick SMS snippets / templates | None | Preset + user-saved SMS snippet chips with Settings CRUD + Editor quick-save persisted in `AppSettingsRepository` | approved | `A3` in cherry-pick round (`D8`) |
| `D9` (Step 0G) | Settings `"Developer Mode"` toggle (`#7`) | `"Test 10s"` FAB always visible (`SchedulesScreen.kt:167-174`); traces always shown | Settings `"Developer Mode"` (default `OFF`) hides `Test 10s` UI, terminal `isTest` history/logs, and `Diagnostic Traces` | approved | `A4` user custom reply (`D9`) |
| `D10` (Step 0G) | Local JSON schedule backup/export | None | Deferred/skipped | declined | `A5: Skip` in cherry-pick round (`D10`) |

**Approval readiness:** PASS — `D1`–`D9` approved (`A1`–`A5`, `A1`–`A4`); `D10` explicitly skipped (`A5`). Zero unresolved implementation gaps.

---

## Reality Check Rows

- `REALITY: premise-table pass All 7 user updates verified against live source files (Theme.kt:45-62, MainActivity.kt:26-30, SchedulesScreen.kt:167-174 & 559-563, ExecutionLogScreen.kt:113-118 & 187, ScheduleDao.kt:15, ScheduleEngine.kt:408,532,715)`
- `REALITY: already-done pass Dual-SIM activeSubscriptionInfoList binding (CallPlacer.kt:63-79), AlarmClock BAL opt-in (PendingIntentFactory.kt:195-210), and Restricted Settings hint (ReadinessScreen.kt:129-164) already exist and will be reused`
- `REALITY: surface-check pass UI surfaces covered across SchedulesScreen, ScheduleEditorSheet, SettingsScreen, ReadinessScreen, ExecutionLogScreen, CallDispatchActivity`
- `REALITY: binding-decisions pass D1-D9 approved; D10 explicitly skipped; SM-M346B Android 17 (API 37) connected with v1.0.0 installed requiring Migration(1, 2)`
- `REALITY: numbers pass 25 v2.0 requirements mapped 1:1 across 5 phases; 0 unmapped requirements; 24 existing JVM tests preserved`
- `REALITY: deferred-asks pass DIAL-01, SCHED-05, UI-04 retained in TODOS.md; D10 JSON export excluded`
- `REALITY: pr-count pass Planned ~18-22 file modifications/additions decomposed cleanly across 5 sequential GSD phases`

---

## Exact Contracts & Schemas (Implementation-Ready Spec)

### 1. Domain Enums, State Machine & Room v2 Schema (`ScheduleModels.kt`, `RoomConverters.kt`, `ScheduleEntity.kt`, `CallAttemptEntity.kt`, `ADialerDatabase.kt`)
- **Channel Enum (`ScheduleType`):**
  ```kotlin
  enum class ScheduleType { CALL, SMS }
  ```
- **Attempt Outcome Enum (`CallAttemptOutcome`):**
  - Existing 11 values + `SENDING`, `SMS_SENT`, `SMS_DELIVERED`, `FAILED_SMS`.
  - `isTerminal`: `this != PENDING && this != DIALING && this != EVALUATING && this != SENDING`
  - `consumesAttemptSlot`: `true` for `ANSWERED_LIKELY`, `UNANSWERED_OR_BUSY`, `UNKNOWN_CALL_LOG`, `SKIPPED`, `FAILED_TELECOM`, `FAILED_BUSY_LINE`, `SMS_SENT`, `SMS_DELIVERED`, `FAILED_SMS`; `false` for `PENDING`, `DIALING`, `EVALUATING`, `SENDING`, `CANCELLED_BY_USER`, `FAILED_PERMISSION`.
- **`ScheduleSnapshot` (`ScheduleModels.kt`) & `ScheduleStateMachine`:**
  - Add `val taskType: ScheduleType = ScheduleType.CALL` to `ScheduleSnapshot`.
  - In `ScheduleStateMachine.onAttemptTerminal(...)`: `stopIfAnswered` triggers `COMPLETED_ANSWERED` ONLY when `schedule.taskType == ScheduleType.CALL && outcome == CallAttemptOutcome.ANSWERED_LIKELY && schedule.stopIfAnswered`. All `SMS_SENT`, `SMS_DELIVERED`, `FAILED_SMS` transitions check `consumesAttemptSlot` -> increment `newCompleted` -> finish `COMPLETED_ALL` or compute `nextTrigger` for `attemptNumber + 1`.
- **`RoomConverters.kt`:**
  - `fromScheduleType(type: ScheduleType): String = type.name`
  - `toScheduleType(value: String): ScheduleType = ScheduleType.entries.firstOrNull { it.name == value } ?: ScheduleType.CALL`
- **`ScheduleEntity` (`schedules`, `version = 2`) new columns with `@ColumnInfo(defaultValue = ...)` & index:**
  - `val taskType: ScheduleType = ScheduleType.CALL` (`@ColumnInfo(defaultValue = "CALL")`)
  - `val messageBody: String? = null` (`TEXT`, nullable)
  - `val isTest: Boolean = false` (`@ColumnInfo(defaultValue = "0")`, indexed via `Index(value = ["isTest"])`)
- **`CallAttemptEntity` (`call_attempts`, `version = 2`) new columns with `@ColumnInfo(defaultValue = ...)`:**
  - `val smsPartCount: Int = 0` (`@ColumnInfo(defaultValue = "0")`)
  - `val smsSentState: String = ""` (`@ColumnInfo(defaultValue = "''")`)
  - `val smsDeliveredState: String = ""` (`@ColumnInfo(defaultValue = "''")`)
  - `val smsSentAtMillis: Long? = null`
  - `val smsDeliveredAtMillis: Long? = null`
- **Explicit `MIGRATION_1_2` SQL (`ADialerDatabase.kt`):**
  ```sql
  ALTER TABLE schedules ADD COLUMN taskType TEXT NOT NULL DEFAULT 'CALL';
  ALTER TABLE schedules ADD COLUMN messageBody TEXT;
  ALTER TABLE schedules ADD COLUMN isTest INTEGER NOT NULL DEFAULT 0;
  CREATE INDEX IF NOT EXISTS index_schedules_isTest ON schedules(isTest);
  ALTER TABLE call_attempts ADD COLUMN smsPartCount INTEGER NOT NULL DEFAULT 0;
  ALTER TABLE call_attempts ADD COLUMN smsSentState TEXT NOT NULL DEFAULT '';
  ALTER TABLE call_attempts ADD COLUMN smsDeliveredState TEXT NOT NULL DEFAULT '';
  ALTER TABLE call_attempts ADD COLUMN smsSentAtMillis INTEGER;
  ALTER TABLE call_attempts ADD COLUMN smsDeliveredAtMillis INTEGER;
  ```
- **Database Builder (`ADialerDatabase.kt`):** Register `.addMigrations(MIGRATION_1_2)` inside `ADialerDatabase.build(context)`.
- **Gradle `androidTest` Schema Assets (`app/build.gradle.kts`):**
  Add `sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")` so `MigrationTestHelper` reads `1.json` & `2.json` cleanly.

### 2. Exact DAO Queries (`ScheduleDao.kt`, `CallAttemptDao.kt`, `ScheduleWithAttempts.kt`)
- **`ScheduleDao.observeAllWithAttempts(includeTests: Boolean = false): Flow<List<ScheduleWithAttempts>>`** (default `= false` preserves existing 0-arg callers until `T6`!):
  ```sql
  SELECT * FROM schedules
  WHERE (:includeTests = 1 OR isTest = 0 OR status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED'))
  ORDER BY
    CASE
      WHEN status = 'ACTIVE' THEN 0
      WHEN status = 'ATTENTION_NEEDED' THEN 1
      WHEN status = 'PAUSED' THEN 2
      ELSE 3
    END,
    CASE WHEN status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')
         THEN COALESCE(nextTriggerAtMillis, updatedAtMillis) END ASC,
    CASE WHEN status NOT IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')
         THEN updatedAtMillis END DESC,
    id DESC
  ```
- **`ScheduleDao.getNonTerminalTestSchedules()`:**
  ```sql
  SELECT * FROM schedules WHERE isTest = 1 AND status IN ('ACTIVE', 'ATTENTION_NEEDED', 'PAUSED')
  ```
- **`AttemptHistoryRow` (`ScheduleWithAttempts.kt`):** Add `val taskType: ScheduleType` and `val isTest: Boolean`.
- **`CallAttemptDao.observeHistoryRows(includeTests: Boolean = false, limit: Int = 200)`** (default `= false` preserves existing 0-arg callers until `T7`!):
  ```sql
  SELECT ca.*, s.contactName AS contactName, s.phoneNumberNormalized AS phoneNumberNormalized,
         s.taskType AS taskType, s.isTest AS isTest
  FROM call_attempts ca
  INNER JOIN schedules s ON ca.scheduleId = s.id
  WHERE (:includeTests = 1 OR s.isTest = 0)
  ORDER BY ca.id DESC
  LIMIT :limit
  ```
- **`CallAttemptDao` Exact SQL Transitions:**
  - `claimForSending`:
    ```sql
    UPDATE call_attempts
    SET outcome = 'SENDING',
        triggeredAtMillis = COALESCE(triggeredAtMillis, :triggeredAtMillis),
        placedAtMillis = :placedAtMillis,
        smsPartCount = :partCount,
        smsSentState = :initialStates,
        smsDeliveredState = :initialStates
    WHERE id = :attemptId AND outcome = 'PENDING'
    ```
  - `claimForEvaluation`:
    ```sql
    UPDATE call_attempts SET outcome = 'EVALUATING'
    WHERE id = :attemptId AND outcome IN ('DIALING', 'SENDING')
    ```
  - `finishEvaluation`:
    ```sql
    UPDATE call_attempts
    SET outcome = :outcome, endedAtMillis = :endedAtMillis, durationSeconds = :durationSeconds,
        matchedCallLogId = :matchedCallLogId, errorDetail = :errorDetail
    WHERE id = :attemptId AND outcome = 'EVALUATING'
    ```
  - `updateSmsPartStates`:
    ```sql
    UPDATE call_attempts
    SET smsSentState = :sentState,
        smsDeliveredState = :deliveredState,
        smsSentAtMillis = COALESCE(:sentAtMillis, smsSentAtMillis),
        smsDeliveredAtMillis = COALESCE(:deliveredAtMillis, smsDeliveredAtMillis)
    WHERE id = :attemptId
    ```
  - `upgradeSmsToDelivered`:
    ```sql
    UPDATE call_attempts
    SET outcome = 'SMS_DELIVERED',
        smsDeliveredState = :deliveredState,
        smsDeliveredAtMillis = :deliveredAtMillis
    WHERE id = :attemptId AND outcome = 'SMS_SENT'
    ```
  - `getOrphanedInFlightAttempts()`:
    ```sql
    SELECT ca.* FROM call_attempts ca
    INNER JOIN schedules s ON ca.scheduleId = s.id
    WHERE s.status = 'ACTIVE' AND ca.outcome IN ('DIALING', 'EVALUATING', 'SENDING')
    ```
  - Retain `getOrphanedDialingOrEvaluatingAttempts()` delegating or aliasing until `T3` switches `ScheduleEngine` cleanly to `getOrphanedInFlightAttempts()`.
  - `hasInFlightAttempt(scheduleId: Long): Boolean`:
    ```sql
    SELECT EXISTS(SELECT 1 FROM call_attempts WHERE scheduleId = :scheduleId AND outcome IN ('DIALING', 'EVALUATING', 'SENDING'))
    ```

### 3. `SmsGateway`, `ScheduleEngine` Unified Lifecycle & `SmsDispatchCoordinator`
- **`SmsGateway` (`SmsSender.kt`) & `SmsSendDispatchResult`:**
  ```kotlin
  sealed interface SmsSendDispatchResult {
      data class Dispatched(val partCount: Int) : SmsSendDispatchResult
      data class PermissionDenied(val reason: String) : SmsSendDispatchResult
      data class Failed(val reason: String) : SmsSendDispatchResult
  }

  interface SmsGateway {
      fun hasSendSmsPermission(): Boolean
      fun divideMessage(message: String): List<String>
      fun sendParts(
          attemptId: Long,
          phoneNumber: String,
          parts: List<String>,
          simSlotIndex: Int?,
          subscriptionId: Int?
      ): SmsSendDispatchResult
  }
  ```
- **`CreateScheduleRequest` Extensions (`ScheduleEngine.kt`):**
  Add `val taskType: ScheduleType = ScheduleType.CALL`, `val messageBody: String? = null`, `val isTest: Boolean = false` (default values preserve all v1.0 unit tests!).
- **`AndroidSmsSender` SIM & API Rules (Decoupled for `T3` Compilation):**
  - Accepts `smsReceiptReceiverClass: Class<*>` (wired in `ADialerApplication` in `T4`, matching `NotificationHelper.shadeReceiverClass` so `T3` compiles before `T4` receiver files exist!).
  - If `subscriptionId != null`: verify `hasReadPhoneStatePermission()` (else `PermissionDenied("Phone state permission needed for SIM selection")`); query `activeSubscriptionInfoList` inside `try/catch (SecurityException)`; match strictly `it.subscriptionId == subscriptionId` (**NO slot fallback** — if absent, return `Failed("Selected SIM is disabled or removed")` matching `CallPlacer.kt:41, 110-114`).
  - If `subscriptionId == null` (System Default):
    1. Query `SubscriptionManager.getDefaultSmsSubscriptionId()` (requires no permission). If `!= SubscriptionManager.INVALID_SUBSCRIPTION_ID`, verify active if `READ_PHONE_STATE` is granted (or use directly if `READ_PHONE_STATE` missing).
    2. Otherwise (`"Ask always"` / unset), if `hasReadPhoneStatePermission()`, fall back to `activeSubscriptionInfoList.firstOrNull()?.subscriptionId` (if empty list, return `Failed("No active SIM card available")`). If `READ_PHONE_STATE` missing, use default `SmsManager` on `< S` or `context.getSystemService(SmsManager::class.java)`.
  - API gate: `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)` on `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S`; `@Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subId)` on API 26–30.
  - Dispatch: `parts.size <= 1` -> `sendTextMessage(...)`; `parts.size > 1` -> `sendMultipartTextMessage(...)`. Catch `SecurityException` -> `PermissionDenied`; catch `IllegalArgumentException` / `RuntimeException` -> `Failed`.
- **`ScheduleEngine` Unified CALL / SMS Rules (`ScheduleEngine.kt`):**
  - Validate in **both** `createSchedule` and `updateSchedule`: for effective `taskType` (`request.taskType` on create, `existing.taskType` on edit), if `effectiveTaskType == ScheduleType.SMS && request.messageBody.isNullOrBlank()`, return `SaveScheduleResult.Error("Enter a message to send")`.
  - In `updateSchedule`: block edits when `latest.outcome in setOf(DIALING, EVALUATING, SENDING)`; preserve `taskType = existing.taskType`, `isTest = existing.isTest`, and `messageBody = if (existing.taskType == ScheduleType.SMS) request.messageBody?.trim() else null`.
  - Unified helper `armScheduleDispatch(schedule: ScheduleEntity, attemptId: Long, attemptNumber: Int, triggerAtMillis: Long): Boolean`:
    - `ScheduleType.CALL -> alarmGateway.scheduleDispatch(schedule.id, attemptId, attemptNumber, triggerAtMillis)`
    - `ScheduleType.SMS -> alarmGateway.scheduleSmsDispatch(schedule.id, attemptId, attemptNumber, triggerAtMillis)`
    Used at **all 8 call sites** (`createSchedule`, `updateSchedule`, `resumeSchedule`, `skipAttempt`, `deferBusyOrCollidingAttempt` x2, `finishEvaluationAndAdvance`, `recoverAndRehydrateOnSystemEvent`).
  - In `finishEvaluationAndAdvance`: explicitly call `alarmGateway.cancelScheduleAlarms(resolvedScheduleId)` before arming attempt `#2` so any leftover `KIND_FALLBACK_TIMEOUT` is cleared on recurring SMS.
  - Add `failInFlightAttemptImmediately(scheduleId, attemptId, outcome, errorDetail)`: calls `tryClaimForEvaluation(attemptId)` (`DIALING`/`SENDING -> EVALUATING`) -> `finishEvaluationAndAdvance(...)` (when `outcome == FAILED_PERMISSION`, transitions schedule to `ATTENTION_NEEDED` and fires permission alert — never leaving `SENDING` stuck!). Keep `failDialingAttemptImmediately(...)` delegating directly to `failInFlightAttemptImmediately(...)` for backward compatibility.
  - Add `cancelActiveTestSchedules()`: iterates `scheduleDao.getNonTerminalTestSchedules()` and stops each cleanly (`"Stopped because Developer Mode was turned off"`).
  - `recoverAndRehydrateOnSystemEvent(eventName, isProcessRestart: Boolean = true, callLogMatchLookup)`:
    - Step 1 (Orphans from `getOrphanedInFlightAttempts()`):
      - `CALL`: existing `DIALING`/`EVALUATING` `CallLog` lookup + `resolveOrphanedAttemptOutcome`.
      - `SMS` + `SENDING`: if `isProcessRestart`, claim `EVALUATING` -> `finishEvaluationAndAdvance(FAILED_SMS, "Interrupted by device restart")`; if `!isProcessRestart`, skip (let live carrier callback/fallback finish!).
      - `SMS` + `EVALUATING`: resolve directly from `smsSentState` (`isNotEmpty() && all { it == 'S' } -> SMS_SENT`, else `FAILED_SMS` `"Interrupted during status evaluation"`) — NEVER call `CallLogHelper` on `SMS`!
    - Step 2 (Re-arm `ACTIVE` schedules): check `if (attemptDao.hasInFlightAttempt(schedule.id)) continue` before inserting `PENDING` or arming alarms, preventing duplicate Attempt #1 creation on `TIME_CHANGED` / `TIMEZONE_CHANGED`!
- **`SmsDispatchCoordinator` (`SmsDispatchCoordinator.kt`) — Pure-JVM Testable:**
  - Injects `ScheduleEngine`, `ScheduleDao`, `CallAttemptDao`, `SmsGateway`, `AlarmGateway`, `ScheduleNotificationGateway`, `Clock`, and owns `smsReceiptMutex = Mutex()`.
  - `dispatchAttempt(scheduleId: Long, attemptId: Long)`:
    1. Load `schedule` (`status == ACTIVE`, `taskType == SMS`) and `attempt` (if `attemptId <= 0L`, resolve `attemptDao.getPendingForSchedule(scheduleId)`) with `outcome == PENDING`.
    2. Check `smsGateway.hasSendSmsPermission()` **before** `claimForSending(...)`; if `false`, call `scheduleEngine.markPermissionNeeded(scheduleId, attempt.id, "Grant SMS permission in Device Readiness")`.
    3. Compute `parts = smsGateway.divideMessage(schedule.messageBody.orEmpty())`; cancel scheduled dispatch alarm (`alarmGateway.cancelDispatchAndWatchdog(scheduleId)`); call `claimForSending(attempt.id, now, now, parts.size, "P".repeat(parts.size))`.
    4. Call `smsGateway.sendParts(...)`:
       - `Dispatched` -> `alarmGateway.scheduleFallbackTimeout(scheduleId, attempt.id, attempt.attemptNumber, now + 30_000L)`.
       - `PermissionDenied(reason)` -> `scheduleEngine.failInFlightAttemptImmediately(scheduleId, attempt.id, CallAttemptOutcome.FAILED_PERMISSION, reason)`.
       - `Failed(reason)` -> `scheduleEngine.failInFlightAttemptImmediately(scheduleId, attempt.id, CallAttemptOutcome.FAILED_SMS, reason)` + `notificationGateway.showSmsResultNotification(scheduleId, label, false, reason)`.
  - `onPartSent(attemptId: Long, partIndex: Int, resultCode: Int)` (under `smsReceiptMutex`):
    - Update char at `partIndex` in `smsSentState` (`RESULT_OK` -> `'S'`, else `'F'`) and store error reason via `OutcomeDisplayFormatter.formatSmsErrorCode(resultCode)`.
    - Persist via `updateSmsPartStates(...)`.
    - When `nextSentState.isNotEmpty() && !nextSentState.contains('P')`:
      - Cancel fallback (`alarmGateway.cancelScheduleAlarms(attempt.scheduleId)`).
      - Call `scheduleEngine.tryClaimForEvaluation(attemptId)` (`SENDING -> EVALUATING`). Only the winner calls `finishEvaluationAndAdvance(...)` and `notificationGateway.showSmsResultNotification(...)`!
      - If `nextSentState.all { it == 'S' }`, check if `attempt.smsDeliveredState.length == partCount && attempt.smsDeliveredState.isNotEmpty() && attempt.smsDeliveredState.all { it == 'D' }`: if true, resolve directly as `CallAttemptOutcome.SMS_DELIVERED`, else `CallAttemptOutcome.SMS_SENT`. If any `'F'`, resolve `CallAttemptOutcome.FAILED_SMS`.
  - `onPartDelivered(attemptId: Long, partIndex: Int, resultCode: Int)` (under `smsReceiptMutex`):
    - Update `smsDeliveredState[partIndex]` (`RESULT_OK` -> `'D'`, else `'F'`). Persist via `updateSmsPartStates(...)`.
    - If `nextDeliveredState.isNotEmpty() && nextDeliveredState.all { it == 'D' }` and `attempt.outcome == CallAttemptOutcome.SMS_SENT`, call `attemptDao.upgradeSmsToDelivered(attemptId, nextDeliveredState, now)` (never re-increments `completedCalls`).
  - `onFallbackTimeout(scheduleId: Long, attemptId: Long)`:
    - If `scheduleEngine.tryClaimForEvaluation(attemptId)` wins while `outcome == SENDING`, call `finishEvaluationAndAdvance(attemptId, CallAttemptOutcome.FAILED_SMS, now, null, null, "Timed out waiting for carrier confirmation")` + `notificationGateway.showSmsResultNotification(scheduleId, label, false, "Timed out waiting for carrier confirmation")`.

### 4. Exact Intent Actions, `PendingIntentFactory`, `AlarmScheduler`, Receivers & Notifications
- **Intent Actions (`PendingIntentFactory.kt`):**
  - `ACTION_DISPATCH_SMS = "com.adialer.app.ACTION_DISPATCH_SMS"`
  - `ACTION_SEND_NOW = "com.adialer.app.ACTION_SEND_NOW"`
  - `ACTION_SMS_SENT = "com.adialer.app.ACTION_SMS_SENT"`
  - `ACTION_SMS_DELIVERED = "com.adialer.app.ACTION_SMS_DELIVERED"`
  - `EXTRA_PART_INDEX = "extra_part_index"`, `EXTRA_PART_COUNT = "extra_part_count"`
- **Request Code Partitioning & `Class<*>` Injection (`PendingIntentFactory.kt`):**
  - Schedule codes (`* 20` multiplier): `((scheduleId % 50_000_000L).toInt() * 20) + kindOffset` (`KIND_ALARM_CLOCK=1`..`KIND_FALLBACK_TIMEOUT=7`, `KIND_SMS_DISPATCH=8`, `KIND_SHADE_SEND_NOW=9`).
  - `createShadeActionPendingIntent`: `when (kindOffset)` maps `KIND_SHADE_SKIP -> "shade_skip"`, `KIND_SHADE_STOP -> "shade_stop"`, `KIND_SHADE_SEND_NOW -> "shade_send_now"`.
  - `createSmsDispatchPendingIntent(context, receiverClass: Class<*>, scheduleId, attemptId, attemptNumber)` (`Class<*>` injected by `AndroidAlarmScheduler`, wired to `SmsDispatchReceiver::class.java` in `T4`!).
  - `createSmsReceiptPendingIntent(context, receiverClass: Class<*>, attemptId, partIndex, partCount, isDelivery)`: explicit `receiverClass` (`SmsReceiptReceiver::class.java` in `T4`), package `context.packageName`, `ACTION_SMS_DELIVERED`/`ACTION_SMS_SENT`, `data = "adialer://sms/${if (isDelivery) "delivered" else "sent"}/$attemptId/$partIndex".toUri()`, requestCode `-(((attemptId % 1_000_000L).toInt() * 1000) + (partIndex.coerceIn(0, 499) * 2) + if (isDelivery) 1 else 0) - 1000`, `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`.
- **`AlarmScheduler.kt`:**
  - Accepts `smsDispatchReceiverClass: Class<*>? = null` (wired in `ADialerApplication` during `T4`).
  - `scheduleSmsDispatch(...)`: `am.setAlarmClock(AlarmClockInfo(triggerAtMillis, showPi), createSmsDispatchPendingIntent(...))` (NO `KIND_WATCHDOG`!).
  - `cancelDispatchAndWatchdog(scheduleId)` & `cancelScheduleAlarms(scheduleId)` cancel `KIND_ALARM_CLOCK`, `KIND_SMS_DISPATCH`, `KIND_WATCHDOG`, and `KIND_FALLBACK_TIMEOUT`.
- **Thin Manifest Receivers (`AndroidManifest.xml`):**
  - `SmsDispatchReceiver` (`android:exported="false"`): `goAsync()` + `withTimeout(8_000L)` -> `smsDispatchCoordinator.dispatchAttempt(scheduleId, attemptId)`.
  - `SmsReceiptReceiver` (`android:exported="false"`): `goAsync()` + `withTimeout(8_000L)` -> `onPartSent` / `onPartDelivered`.
  - `ShadeActionReceiver` (`android:exported="false"`): accepts `ACTION_SEND_NOW` (calling `smsDispatchCoordinator.dispatchAttempt(scheduleId, 0L)`), `ACTION_SKIP_NEXT`, `ACTION_STOP_SEQUENCE`.
  - `DispatchWatchdogReceiver`: `ACTION_DISPATCH_WATCHDOG` guards `schedule.taskType == ScheduleType.CALL`; `ACTION_FALLBACK_TIMEOUT` routes `outcome == SENDING` to `smsDispatchCoordinator.onFallbackTimeout(...)`.
  - `BootAndPackageReceiver`: passes `isProcessRestart = (action == ACTION_BOOT_COMPLETED || action == ACTION_MY_PACKAGE_REPLACED)`.
- **`NotificationHelper.kt`:**
  - Add `CHANNEL_SMS_RESULTS` (`"Scheduled SMS Results"`, `IMPORTANCE_DEFAULT`).
  - `showCountdown`: if `schedule.taskType == ScheduleType.SMS`, title `"SMS $attemptNumber/${schedule.totalCalls} to $label"`, text `"Scheduled message queued"` (zero SMS text on lockscreen!), action `"Send Now"` via `PendingIntent.getBroadcast` (`ShadeActionReceiver`, `ACTION_SEND_NOW`, `KIND_SHADE_SEND_NOW`).
  - `showSmsResultNotification(scheduleId, contactLabel, success, detail)`: ID `3_000_000 + countdownNotificationId(scheduleId)`, `CHANNEL_SMS_RESULTS`, `openReadiness = false`.

### 5. Preferences Schema, Theme, Cold-Start Splash & Readiness (`AppSettingsRepository`, `Theme.kt`, `ReadinessScreen.kt`)
- **`AppSettings` (`SharedPreferences` `"adialer_settings"` injectable in `AppSettingsRepository`):**
  - `themeMode: ThemeMode` (`SYSTEM` | `LIGHT` | `DARK`, key `"theme_mode"`, default `SYSTEM`)
  - `amoledBlack: Boolean` (key `"amoled_black"`, default `false`)
  - `dynamicColor: Boolean` (key `"dynamic_color"`, default `true`)
  - `developerMode: Boolean` (key `"developer_mode"`, default `false`)
  - `defaultCancelShieldSeconds: Int` (`0` | `3` | `5`, key `"default_shield_sec"`, default `3`)
  - `defaultChimeEnabled: Boolean` (key `"default_chime"`, default `true`)
  - `defaultSpeakerphoneEnabled: Boolean` (key `"default_speakerphone"`, default `false`)
  - `defaultSimSlotIndex: Int?` (key `"default_sim_slot"`, default `null`)
  - `defaultSubscriptionId: Int?` (key `"default_sub_id"`, default `null`)
  - `defaultRepeatCount: Int` (key `"default_repeat_count"`, default `3`)
  - `defaultIntervalMillis: Long` (key `"default_interval_ms"`, default `60_000L`)
  - `defaultStopIfAnswered: Boolean` (key `"default_stop_if_answered"`, default `true`)
  - `smsTemplates: List<String>` (JSON array key `"sms_templates"`, default `["On my way!", "Please call me when free.", "Running 10 minutes late.", "Reached safely."]`)
- **Zero-Flash Startup & Dynamic System Bars:**
  - `res/values-night/themes.xml`: `android:Theme.Material.NoActionBar` with `android:windowBackground="#000000"`.
  - `ADialerApplication` injects `UiModeManager` night-mode callback (API 31+) syncing `ThemeMode` to `MODE_NIGHT_AUTO`/`NO`/`YES` without tying unit tests to Android framework.
  - `MainActivity` & `CallDispatchActivity` compute `initialDark` synchronously before `enableEdgeToEdge(...)` and update inside `LaunchedEffect(darkTheme)` with `SystemBarStyle.dark(TRANSPARENT)` vs `SystemBarStyle.light(TRANSPARENT, TRANSPARENT)`.
  - `Theme.kt`: resolves Light/Dark/Dynamic scheme first (keeping `amoledBlack: Boolean = false, dynamicColor: Boolean = true` defaults so `T2` builds cleanly before `T5`), then applies AMOLED `.copy(background = Color.Black, surface = Color.Black, surfaceTint = Color.Unspecified, surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0D0D0D), surfaceContainer = Color(0xFF141414), surfaceContainerHigh = Color(0xFF1D1D1D), surfaceContainerHighest = Color(0xFF262626), outlineVariant = Color(0xFF2C2C2E), onBackground = Color(0xFFE6E6EA), onSurface = Color(0xFFE6E6EA))`. `LocalIsAmoled` gives cards `BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)`.
- **`ReadinessHelper` & `ReadinessScreen` (`SEND_SMS` Restricted Settings Fallback):**
  - `SEND_SMS` item uses `isRequired = false` (`"Required for Scheduled SMS"` section) so Call-only readiness chip remains `"Ready"`.
  - Unwrap `Context.findActivity()` before `ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.SEND_SMS)`: when `RequestPermission` returns `false` silently (Android 13–17 Restricted Settings), automatically surface `"Open App Info (Allow restricted settings)"` (`openAppDetailsSettings`). Update Sideloaded APK Tip copy to list `SMS`, `Full-Screen Alerts`, and `Display over other apps`.

### 6. Unified `ScheduleDraft`, `DashboardFilter`, Snippets & `OutcomeDisplayFormatter`
- **`ScheduleDraft` (`ScheduleDraft.kt`):**
  ```kotlin
  data class ScheduleDraft(
      val editingId: Long? = null,
      val taskType: ScheduleType = ScheduleType.CALL,
      val contactName: String = "",
      val phoneRaw: String = "",
      val messageBody: String = "",
      val initialDateTimeMillis: Long,
      val quickOffsetMillis: Long? = null,
      val totalCalls: Int = 3,
      val intervalMillis: Long = 60_000L,
      val stopIfAnswered: Boolean = true,
      val simSlotIndex: Int? = null,
      val subscriptionId: Int? = null,
      val chimeEnabled: Boolean = true,
      val speakerphoneEnabled: Boolean = false,
      val cancelShieldSeconds: Int = 3,
      val isTest: Boolean = false
  )
  ```
  - Quick start-time chips (`+1m`, `+5m`, `+15m`, `+1h`, plus `+10s` only when `developerMode == true`) set `quickOffsetMillis` evaluated against `System.currentTimeMillis()` at Save time (retaining full second precision); Date/Time pickers clear `quickOffsetMillis = null`.
  - When `taskType == ScheduleType.SMS`, `ScheduleEditorSheet` hides `stopIfAnswered`, `0s/3s/5s` Cancel Shield selector, Pre-call Chime, and Speakerphone. When `editingSchedule != null`, `taskType` segmented toggle is locked.
  - Snippets (`SMS-07`, `D8`): `SettingsScreen` provides full snippet list add/delete CRUD (`SET-04`); `ScheduleEditorSheet` renders tappable snippet chips + inline `"+ Save"` action for the current message body.
- **`DashboardFilter` (`MainViewModel.kt`):**
  `ALL("All")`, `CALLS("Calls")`, `MESSAGES("Messages")`, `ACTIVE("Active")` (matches `ScheduleStatus.ACTIVE` with `DIALING`/`EVALUATING`/`SENDING` attempts), `WAITING("Waiting")` (matches `ScheduleStatus.ACTIVE` with none of `DIALING`/`EVALUATING`/`SENDING`), `PAUSED("Paused")`, `ATTENTION_NEEDED("Attention Needed")`, `HISTORY("History")`. (`CALLS` and `MESSAGES` filter all visible schedules by `taskType`.)
- **`Repeat Last` & Per-Card `Repeat` (`MainViewModel.kt`, `SchedulesScreen.kt`):**
  - `Repeat Last` derives from **unfiltered** `allSchedulesFlow.filter { devMode || !it.schedule.isTest }.maxByOrNull { it.schedule.createdAtMillis }`.
  - Both create `ScheduleDraft(editingId = null, ..., initialDateTimeMillis = now + 120_000L, isTest = false)` validating `subscriptionId` against live `availableSims` (falling back to `null` System Default if removed).
- **`OutcomeDisplayFormatter` + `ExecutionLogScreen` (`Activity Logs`):**
  - Formats all `CallAttemptOutcome`, `ScheduleStatus`, trace categories, Android action strings (`TIME_SET`, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_CHANGED`, `TIMEZONE_CHANGED`, `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, `ACTION_CALL`, stripping `android.intent.action.` / `android.app.action.` prefixes), and permission strings (`CALL_PHONE`, `SEND_SMS`, `READ_PHONE_STATE`, `READ_CALL_LOG`) without underscores — both at log write time and on legacy DB rows via token replacement.
  - `ExecutionLogScreen`: TopAppBar `"Activity Logs"`, `All | Calls | Messages` `FilterChip` bar (`LOG-03`), Tab 0 labeled `"Activity (${attempts.size})"` when `developerMode == true`. When `developerMode == false`, hides `PrimaryTabRow`, `Diagnostic Traces`, `Copy Diagnostics`, and `Clear Diagnostic Traces`.
  - Toggling `Developer Mode` `OFF` in Settings calls `scheduleEngine.cancelActiveTestSchedules()` so no hidden `isTest` alarm remains armed.

---

## Step 0I — Temporal Interrogation

```text
HOUR 1 (Phase 1 — Foundations):
  - Room v2 entities (@ColumnInfo defaultValue), MIGRATION_1_2 SQL, androidTest schema assets, MigrationTestHelper.
  - ScheduleDao two-branch ORDER BY (active ASC, history DESC) + CallAttemptDao SQL projection & transitions.
  - Injectable AppSettingsRepository (sync SharedPreferences + StateFlow) + values-night/themes.xml + AMOLED tokens.

HOUR 2-3 (Phase 2 — Formatting, SMS Engine & Receivers):
  - OutcomeDisplayFormatter + SmsSegmentCalculator (full GSM 03.38 + 2-septet extension chars) + unit tests.
  - PendingIntentFactory (*20 multiplier, negative receipt codes) + AlarmScheduler (SMS dispatch/cancel).
  - SmsGateway / AndroidSmsSender (READ_PHONE_STATE guard, strict SIM match, getDefaultSmsSubscriptionId, API >=31 vs 26-30, 1-part sendTextMessage).
  - ScheduleEngine + SmsDispatchCoordinator (pre-claim SEND_SMS, post-claim failInFlight, boot-only SENDING sweep, DELIVERED-before-SENT check) + thin receivers + Readiness App Info fallback.

HOUR 4-5 (Phases 3 & 4 — Settings, Unified Editor, Repeat & Clean Logs):
  - MainActivity & CallDispatchActivity sync + LaunchedEffect SystemBarStyle.light/dark; adjustResize on MainActivity.
  - SettingsScreen (Appearance, 0s/3s/5s Defaults, Snippet CRUD, Readiness, BuildConfig Version, Developer Mode).
  - ScheduleEditorSheet (ScheduleDraft, locked edit taskType, exact-second quickOffsetMillis chips, counter, snippets, inline SEND_SMS).
  - SchedulesScreen (unfiltered Repeat Last, per-card Repeat, DashboardFilter, AMOLED borders, Dev-Mode gated Test 10s).
  - ExecutionLogScreen (Activity Logs All|Calls|Messages, Dev-Mode gating, SMS-redacted Copy Diagnostics, zero underscores).

HOUR 6+ (Phase 5 — Verification & SM-M346B Hardware QA):
  - JVM unit tests + Room Migration(1,2) & descending History instrumentation tests on SM-M346B.
  - Lint + Debug/Release APK builds (versionCode 2, versionName 2.0.0).
  - Android CLI (android run, android screen, android layout) live verification in Light, Dark, and Pure Black AMOLED.
```

---

## What Already Exists (Reuse Map)

- `ScheduleEngine.kt`: Atomic Room transactions, `bootMutex`, `IntervalPolicy`, `ScheduleStateMachine`, `skipAttempt`, `stopSequence`, `pauseSchedule`, `resumeSchedule`, `recoverAndRehydrateOnSystemEvent`.
- `AndroidAlarmScheduler` (`AlarmScheduler.kt`) & `PendingIntentFactory.kt`: `setAlarmClock` + `scheduleFallbackTimeout` + `cancelScheduleAlarms`.
- `CallPlacer.kt:63-79`: `SubscriptionManager.activeSubscriptionInfoList` Dual-SIM discovery.
- `ReadinessHelper.kt` & `ReadinessScreen.kt`: SDK-gated checks + Restricted Settings tip.
- `PhoneValidator.kt`: Emergency number blocker & phone masking.

---

## Dream State Delta

- **Before (v1.0):** Call-only scheduler, system-only dark mode, no Settings screen, ascending history, raw `ENUM_WITH_UNDERSCORES` in logs, `"Test 10s"` & `"Diagnostic Traces"` permanently exposed, no Repeat workflow.
- **After (v2.0):** Unified Call + Offline Dual-SIM SMS scheduler, Settings hub with Light/Dark/System + `#000000` AMOLED + Task Defaults (`0s/3s/5s`) + Snippets + App Version + Developer Mode gate, 2-tap `Repeat Last` & per-card `Repeat`, descending homepage History, zero-underscore Activity Logs, ready for v2.1 weekday rules & Glance widget.

---

## Section 1: Architecture Review

### Full System Architecture

```text
+---------------------------------------------------------------------------------+
|                                 UI LAYER (Compose M3)                           |
|  MainActivity + CallDispatchActivity (sync + LaunchedEffect SystemBarStyle)     |
|  |-- ADialerTheme (SYSTEM / LIGHT / DARK + AMOLED #000000 + LocalIsAmoled)      |
|  |-- SchedulesScreen (Repeat Last, DashboardFilter, Repeat, Dev Test 10s)       |
|  |-- ScheduleEditorSheet (ScheduleDraft, Call|Message, Quick Chips, Snippets)   |
|  |-- SettingsScreen (Theme, Defaults 0/3/5s, Snippets, Readiness, Dev, Version) |
|  |-- ExecutionLogScreen (Activity Logs All|Calls|Msgs; Dev Diagnostic Traces)   |
|  +-- ReadinessScreen (Calls Req, SMS Permission + App Info Restricted Fallback) |
+----------------------------------------+----------------------------------------+
                                         | observes / mutates
                                         v
+---------------------------------------------------------------------------------+
|                         STATE & PREFERENCES (AppContainer)                      |
|  MainViewModel <---> AppSettingsRepository (SharedPreferences + StateFlow)      |
|        |                                                                        |
|        v                                                                        |
|  ScheduleEngine (txRunner, bootMutex) <--------> SmsDispatchCoordinator         |
+---+-----------------------------+------------------------------+----------------+
    |                             |                              |
    v (Room v2 / MIGRATION_1_2)   v (AlarmScheduler)             v (NotificationHelper)
+-------------------------+   +-----------------------+    +-------------------------+
| ADialerDatabase         |   | AlarmManager          |    | Countdown (Call/Send    |
| - schedules (+taskType, |   | - Call: setAlarmClock |    |   Now/Skip/Stop),       |
|   messageBody, isTest)  |   |   -> CallDispatchAct. |    | FSI Watchdog, Alerts,   |
| - call_attempts (+sms*) |   |   +2s Watchdog        |    | CHANNEL_SMS_RESULTS     |
| - diagnostic_logs       |   | - SMS: setAlarmClock  |    +-------------------------+
+-------------------------+   |   -> SmsDispatchRcvr  |
                              |   +30s Fallback       |
                              +-----------+-----------+
                                          |
               +--------------------------+--------------------------+
               v (CALL)                                              v (SMS)
   CallDispatchActivity (0/3/5s Shield)                   SmsDispatchReceiver / Shade Send Now
   -> CallPlacer (TelecomManager)                         -> SmsDispatchCoordinator
   -> CallMonitorService (FGS)                            -> AndroidSmsSender (subId)
   -> CallLogHelper -> Eval                               -> SmsReceiptReceiver (exported=false)
                                                             (SMS_SENT -> advance; DELIVERED -> upgrade)
```

### Data Flow — Four Paths (SMS Dispatch & Settings/Theme)

```text
HAPPY PATH (SMS):
  Save ScheduleDraft(SMS) -> ScheduleEngine.createSchedule -> Room insert(PENDING)
  -> setAlarmClock(SmsDispatchReceiver) + Countdown Notification ("Send Now / Skip / Stop")
  -> Trigger -> SmsDispatchReceiver -> SmsDispatchCoordinator.dispatchAttempt:
     hasSendSmsPermission -> claimForSending(PENDING->SENDING) -> AndroidSmsSender.sendParts
  -> arm +30s fallback -> SmsReceiptReceiver -> onPartSent(RESULT_OK all parts)
  -> cancel +30s fallback -> tryClaimForEvaluation -> finishEvaluation(SMS_SENT or SMS_DELIVERED)
  -> CHANNEL_SMS_RESULTS notify + arm attempt #2 (if N > 1)

NIL / EMPTY / ERROR PATHS:
  - Blank messageBody -> createSchedule & updateSchedule return Error("Enter a message to send")
  - subscriptionId == null -> DefaultSmsSubId -> active SIM fallback -> clean Failed if no SIM
  - SEND_SMS revoked pre-claim -> markPermissionNeeded(ATTENTION_NEEDED)
  - SecurityException post-claim -> failInFlightAttemptImmediately(FAILED_PERMISSION -> ATTENTION_NEEDED)
  - Carrier failure / +30s timeout -> tryClaimForEvaluation -> FAILED_SMS + showSmsResultNotification(false)
```

### State Machine (Extended for CALL + SMS)

```text
SCHEDULE STATUS:
  [ACTIVE] --(all N done)--> [COMPLETED_ALL]
  [ACTIVE] --(CALL + stopIfAnswered + ANSWERED_LIKELY)--> [COMPLETED_ANSWERED]
  [ACTIVE] --(user Stop / Delete / DevMode-OFF active test)--> [CANCELLED]
  [ACTIVE] --(Pause)--> [PAUSED] --(Resume)--> [ACTIVE]
  [ACTIVE] --(missing CALL_PHONE/SEND_SMS/EXACT_ALARM)--> [ATTENTION_NEEDED] --(Resume)--> [ACTIVE]

ATTEMPT OUTCOME:
  [PENDING] --(CALL)--> [DIALING] --(CallMonitor/Fallback)--> [EVALUATING] --> [ANSWERED_LIKELY | UNANSWERED_OR_BUSY | UNKNOWN_CALL_LOG | FAILED_TELECOM]
  [PENDING] --(SMS)--> [SENDING] --(SMS_SENT all parts / +30s fallback)--> [EVALUATING] --> [SMS_SENT | SMS_DELIVERED | FAILED_SMS]
  [SMS_SENT] --(SMS_DELIVERED all parts, in-place)--> [SMS_DELIVERED] (completedCalls untouched)
  [PENDING] --(Skip / Stop / Perm / BusyExhausted)--> [SKIPPED | CANCELLED_BY_USER | FAILED_PERMISSION | FAILED_BUSY_LINE]
  [SENDING] --(SecurityException post-claim)--> [EVALUATING] --> [FAILED_PERMISSION]
```

---

## Section 2: Error & Rescue Map

| Method / Codepath | What Can Go Wrong | Exception / Failure Class | Rescued? | Rescue Action | User Sees |
|---|---|---|---|---|---|
| `SmsDispatchCoordinator.dispatch` | `SEND_SMS` missing pre-claim | Missing permission | Y | `markPermissionNeeded(..., "Grant SMS permission in Readiness")` | Attention Needed + Readiness alert |
| `AndroidSmsSender.sendParts` | `SEND_SMS` revoked post-claim | `SecurityException` | Y | `failInFlightAttemptImmediately(FAILED_PERMISSION)` | Attention Needed + Readiness alert |
| `AndroidSmsSender.sendParts` | Invalid arg / dead SIM / `"Ask always"` w/ no SIM | `IllegalArgumentException` / empty subs | Y | `DefaultSmsSubId` -> active SIM -> `failInFlightAttemptImmediately(FAILED_SMS)` | `"No active SIM card available"` |
| `SmsDispatchCoordinator.onPartSent` | Radio off / no service / limit exceeded | Carrier `resultCode != RESULT_OK` | Y | `tryClaimForEvaluation` -> `FAILED_SMS` + result notification | `"No cellular service"` / `"Airplane mode on"` |
| `SmsDispatchCoordinator.onFallbackTimeout` | Carrier omits `SMS_SENT` | Missing broadcast | Y | `tryClaimForEvaluation(SENDING)` -> `FAILED_SMS` + result notification | Schedule advances/completes cleanly |
| `ADialerDatabase` upgrade | Existing v1.0 DB opened by v2.0 | Schema mismatch | Y | Explicit `MIGRATION_1_2` verified via `MigrationTestHelper` | Seamless upgrade keeping v1.0 data |
| `AppSettingsRepository` | Corrupt enum/JSON in prefs | `IllegalArgumentException` | Y | `runCatching` fallback to defaults | App boots safely in default theme |
| `MainActivity` / `CallDispatchActivity` | Override theme mismatches OS bar icons | Stale system bar tint | Y | Sync init + `LaunchedEffect(darkTheme)` `SystemBarStyle` | Status/nav bar icons match instantly |

### Failure Modes Registry

| Codepath | Failure Mode | Rescued? | Test? | User Sees? | Logged? |
|---|---|---|---|---|---|
| `SmsDispatchCoordinator` | `SEND_SMS` missing pre-claim or post-claim | Y | Y | Attention Needed alert + Readiness | Y |
| `BootAndPackageReceiver` | Process killed during `SENDING` on reboot/upgrade | Y (boot-only sweep) | Y | `"Interrupted by device restart"` | Y |
| `SmsDispatchCoordinator` | Interleaved `DELIVERED`-before-`SENT` or timeout race | Y (`smsReceiptMutex` + `tryClaimForEvaluation`) | Y | Accurate single count + Delivered status | Y |
| `SmsDispatchCoordinator` | Carrier omits `SMS_DELIVERED` | Y (advances on `SMS_SENT`) | Y | `"Sent"` cleanly | Y |
| `ScheduleDao` | History sorted oldest-first | Y (2-branch `ORDER BY`) | Y | Newest History items at top | N/A |
| `OutcomeDisplayFormatter` | Raw underscore enum/action/perm token | Y (formatter + sanitizer) | Y | Clean readable words everywhere | N/A |

---

## Section 3: Security & Threat Model

1. **Intent & Broadcast Spoofing (`SmsDispatchReceiver`, `SmsReceiptReceiver`)** — `android:exported="false"`; `PendingIntent.FLAG_IMMUTABLE`, explicit component + package, unique `adialer://` data URI.
2. **`PendingIntent` Request Code Collisions** — `* 20` multiplier (`1..9`); negative codes `-(((attemptId % 1M) * 1000) + part * 2 + isDelivery) - 1000` (up to 500 SMS parts).
3. **PII / Private SMS Leakage** — `ScheduleEngine` traces log part count only; lockscreen countdown shows no SMS body; `buildMaskedDiagnosticsText()` masks phone numbers and redacts SMS bodies.
4. **Emergency Number SMS Guard** — `PhoneValidator.validate(...)` runs on `CALL` and `SMS`.
5. **Uncached Runtime Permissions** — `ContextCompat.checkSelfPermission` queried live every time (`SEND_SMS`, `CALL_PHONE`, `READ_PHONE_STATE`) + `try/catch (SecurityException)`.
6. **SQL Injection** — Parameterized Room queries exclusively.

---

## Section 4: Data Flow & Interaction Edge Cases

### Data Flow with Shadow Paths

```text
ScheduleDraft -> PhoneValidator + MsgValidator -> AppSettings Defaults -> Room Tx -> AlarmClock
   |                |                              |                      |          |
   blank/emerg.     blank SMS body                 corrupt JSON/enum      constraint exact alarm revoked
   -> inline err    -> inline err                  -> default fallback    -> rollback -> ATTENTION_NEEDED
```

### Async Ordering: Interleaved `DELIVERED`-before-`SENT`, `+30s` Fallback & User `Stop`

```text
Time | SmsCoord (Part 0 SENT) | SmsCoord (Part 0 DELIV) | SmsCoord (Part 1 SENT) | Watchdog (+30s)
-----+------------------------+-------------------------+------------------------+-----------------
t1   | smsReceiptMutex lock   |                         |                        |
t2   | sent="SP", deliv="PP"  | Waiting on mutex        |                        |
t3   | smsReceiptMutex unlock |                         |                        |
t4   |                        | smsReceiptMutex lock    |                        |
t5   |                        | sent="SP", deliv="DP"   |                        |
t6   |                        | sent still 'P' -> wait  | Waiting on mutex       |
t7   |                        | smsReceiptMutex unlock  |                        |
t8   |                        |                         | smsReceiptMutex lock   |
t9   |                        |                         | sent="SS" (all != 'P') |
t10  |                        |                         | cancelFallback;        |
t11  |                        |                         | tryClaimForEvaluation  | tryClaim returns
     |                        |                         | -> finishEval(SMS_SENT)| false -> NO-OP!
     |                        |                         | unlock                 |
```

### Interaction Edge Cases Matrix

| Interaction | Edge Case | Handled? | How? |
|---|---|---|---|
| Double-tap Save / Repeat | Duplicate schedules created | Y | `_isSaving` guard + disabled Save button |
| Keyboard over SMS box / dialog | IME obscures Message body or buttons | Y | `adjustResize` on `MainActivity`; clean scroll/IME behavior inside `ModalBottomSheet` (verified on `SM-M346B`) |
| Theme switch while active | `CallDispatchActivity` or status bar icons stale | Y | Synchronous init + `LaunchedEffect(darkTheme)` `SystemBarStyle.light/dark` on both activities |
| AMOLED when Light mode chosen | Ambiguous toggle | Y | AMOLED switch disabled with helper note when forced to Light |
| Repeat on deleted SIM | Historical `subscriptionId` removed | Y | Validated against `availableSims`; falls back to System Default |
| Edit active CALL schedule | Flipping `CALL -> SMS` mid-sequence | Y | `taskType` selector locked when `editingSchedule != null` |
| Restricted `SEND_SMS` block | Android 13–17 returns `false` silently | Y | `findActivity()` + `!shouldShowRequestPermissionRationale` -> `"Open App Info"` fallback |
| Toggle Dev Mode OFF w/ active test | Ghost `Test 10s` alarm fires hidden | Y | Disabling Dev Mode calls `cancelActiveTestSchedules()` |

---

## Section 5: Code Quality Review

- **Zero Duplication:** `SmsDispatchCoordinator` shared by `SmsDispatchReceiver` & `ShadeActionReceiver`; `armScheduleDispatch` helper across all 8 `ScheduleEngine` call sites; single `OutcomeDisplayFormatter`; single `ScheduleDraft`.
- **Shallow Cyclomatic Complexity:** `ScheduleEngine` delegates SMS receipt/dispatch tracking cleanly to `SmsDispatchCoordinator`.

---

## Section 6: Test Review

```text
           /\       1. Live Device QA on SM-M346B (Android CLI + ADB: Themes, Settings, SMS, Repeat, Logs)
          /  \      2. Room Migration (1->2) & Descending History Instrumentation Tests (ADialerDatabaseTest)
         /----\     3. ConcurrencyAndEngineTest + ScheduleEngineSmsTest (Multipart, Fallback, Boot, DevMode)
        /------\    4. Pure-Kotlin Domain Tests: SmsSegmentCalculator, OutcomeDisplayFormatter, AppSettings
```

- `OutcomeDisplayFormatterTest`: zero `_` across all enums, categories, actions, permissions, and legacy DB traces (`no_claim=none beyond protects`).
- `SmsSegmentCalculatorTest`: GSM-7 160/153 + 2-septet extension chars (`^{}\[~]|€`) vs UCS-2 70/67 (`no_claim=pure Kotlin implementation verified against GSM 03.38`).
- `AppSettingsRepositoryTest`: injectable `InMemorySharedPreferences` testing cold read, `0s/3s/5s` shield, snippet CRUD (`no_claim=in-memory prefs fake; UiModeManager no-op lambda`).
- `ScheduleEngineSmsTest`: single/multipart SMS, `DELIVERED`-before-`SENT`, duplicate callback idempotency, carrier failures, `+30s` fallback race, `Send Now`, boot-only `SENDING` sweep, `TIME_CHANGED` non-duplication, and Dev-Mode OFF active test cancellation (`no_claim=carrier radio mocked via FakeSmsGateway`).
- `ADialerDatabaseTest` (on `SM-M346B`): `MigrationTestHelper` `1 -> 2` preserving v1 rows + SQL descending History + SQL `isTest` filtering (`no_claim=SQLite/Room verified on physical Android 17`).

---

## Section 7–10: Performance, Observability, Deployment & Trajectory

- **Performance:** 1-sec ticker runs only when `ACTIVE` schedules are visible; synchronous `SharedPreferences` + `values-night/themes.xml` prevent frame-1 flash; `index_schedules_isTest` + SQL `WHERE` before `LIMIT 200`.
- **Observability:** Clean `"Activity Logs"` by default; `Developer Mode = ON` unlocks `Test 10s`, `isTest` logs, `Diagnostic Traces` (sanitized), and masked/SMS-redacted `Copy Diagnostics`.
- **Deployment:** `versionCode = 2`, `versionName = "2.0.0"`, `androidTest` schema assets dir, `MIGRATION_1_2`, `2.json` exported via KSP.
- **Trajectory:** Reversibility `4/5`; `SCHED-05` & `UI-04` extend cleanly atop `ScheduleType` & `ScheduleDao`.

---

## Section 11: Design & UX Review (`impeccable` Operate Mode)

- **Homepage (`SchedulesScreen`):** Top bar (`ADialer`, Readiness chip, Activity Logs icon, Settings gear icon) -> Unfiltered `Repeat Last` quick bar -> `DashboardFilter` chips (`All`, `Calls`, `Messages`, `Active`, `Waiting`, `Paused`, `Attention Needed`, `History`) -> Channel-coded cards (`Sending`/`Dialing`, SMS snippet, Call-only badges hidden on SMS, `Repeat` button on every card) -> `New Schedule` FAB (`Test 10s` visible strictly when `Developer Mode == true`).
- **Settings (`SettingsScreen`):** Appearance (`System/Light/Dark`, `AMOLED`, `Dynamic Color`, preview card), Scheduling Defaults (`0s/3s/5s` shield, chime, speakerphone, SIM, repeat count, interval, stop-if-answered), Custom SMS Snippets CRUD, Device Readiness link, `Developer Mode` switch, About / Version (`BuildConfig.VERSION_NAME`, `VERSION_CODE`).
- **AMOLED Palette:** `#000000` canvas, `#0D0D0D`/`#141414`/`#1D1D1D`/`#262626` stepped surfaces, `BorderStroke(1.dp, outlineVariant = #2C2C2E)` via `LocalIsAmoled`, `#E6E6EA` text.

### User Flow Diagram

```text
[SchedulesScreen (Home)]
   |-- Gear Icon ---------> [SettingsScreen] (Theme, Defaults 0/3/5s, Snippets, Readiness, Dev Mode, Version)
   |-- Logs Icon ---------> [ExecutionLogScreen] ("Activity Logs" All|Calls|Messages; +Diagnostic Traces if Dev ON)
   |-- Readiness Chip ----> [ReadinessScreen] (Calls Req, SMS Permission + App Info fallback, Safeguards)
   |-- Repeat Last / Card Repeat ---> [ScheduleEditorSheet (ScheduleDraft, editingId=null, +2m default)]
   +-- New Schedule FAB ------------> [ScheduleEditorSheet (Call|Message, Defaults, Quick Chips, Snippets)]
```

---

## NOT in scope

- **Deferred (`TODOS.md`):** `DIAL-01`, `SCHED-05`, `UI-04`.
- **Skipped (`D10`):** Local JSON schedule backup/export.
- **Excluded:** Accessibility WhatsApp automation; cloud/`INTERNET` permission.

---

## Implementation Tasks (Aligned 1:1 with Roadmap `01-01`..`05-01`)

- [ ] **T1 (`01-01`, P1, human: ~4h / CC: ~20min)** — `Data & Migration` — Add `ScheduleType`, `ScheduleSnapshot.taskType`, new `CallAttemptOutcome`s, Room v2 `@ColumnInfo(defaultValue)` columns, `RoomConverters` `ScheduleType`, `MIGRATION_1_2` + `.addMigrations(MIGRATION_1_2)`, `2.json`, `ScheduleDao` (`observeAllWithAttempts(includeTests = false)` descending History + `getNonTerminalTestSchedules()`) + `CallAttemptDao` (`observeHistoryRows(includeTests = false)` `taskType`/`isTest` + `SENDING` SQL transitions + `getOrphanedDialingOrEvaluatingAttempts` bridge), `app/build.gradle.kts` `androidTest` schema assets, `ConcurrencyAndEngineTest` `InMemoryDb` update, and `MigrationTestHelper` + History sorting tests in `ADialerDatabaseTest`.
  - Files: `ScheduleModels.kt`, `ScheduleEntity.kt`, `CallAttemptEntity.kt`, `ScheduleWithAttempts.kt`, `RoomConverters.kt`, `ScheduleDao.kt`, `CallAttemptDao.kt`, `ADialerDatabase.kt`, `app/build.gradle.kts`, `app/schemas/.../2.json`, `ADialerDatabaseTest.kt`, `ConcurrencyAndEngineTest.kt`
  - Verify: `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest`
- [ ] **T2 (`01-02`, P1, human: ~3h / CC: ~15min)** — `Settings Store & AMOLED Theme` — Implement `AppSettings`, injectable `AppSettingsRepository` (`SharedPreferences` + `StateFlow` + night-mode callback + snippet CRUD), `ADialerTheme` (Light/Dark/AMOLED `surfaceContainer*` with `amoledBlack = false`, `dynamicColor = true` defaults + `LocalIsAmoled` border helper), `res/values-night/themes.xml`, `ADialerApplication` wiring (`UiModeManager`), and `AppSettingsRepositoryTest`.
  - Files: `AppSettings.kt`, `AppSettingsRepository.kt`, `Theme.kt`, `ADialerApplication.kt`, `res/values-night/themes.xml`, `AppSettingsRepositoryTest.kt`
  - Verify: `./gradlew :app:testDebugUnitTest`
- [ ] **T3 (`02-01`, P1, human: ~5h / CC: ~25min)** — `Formatter, SMS Coordinator & Engine` — Implement `OutcomeDisplayFormatter`, `SmsSegmentCalculator` (GSM 03.38 + extension table), `SmsGateway`/`AndroidSmsSender` (`Class<*>` `smsReceiptReceiverClass` param), `PendingIntentFactory` (`*20` + negative receipt codes + `Class<*>` receiver params + `ACTION_*`), `AlarmScheduler` (`Class<*>` `smsDispatchReceiverClass`, `scheduleSmsDispatch`, cancel `KIND_SMS_DISPATCH`), `NotificationHelper` (`CHANNEL_SMS_RESULTS`, SMS shade `"Send Now"`), `ScheduleStateMachine` + `ScheduleEngine` (`CreateScheduleRequest` fields, unified `armScheduleDispatch`, `updateSchedule` `SENDING` lock & body check, `cancelActiveTestSchedules`, `failInFlightAttemptImmediately` + `failDialingAttemptImmediately` delegate, `isProcessRestart = true` default), `SmsDispatchCoordinator`, and `ConcurrencyAndEngineTest` (`FakeAlarmGateway` + `FakeNotificationGateway`) + unit tests.
  - Files: `OutcomeDisplayFormatter.kt`, `SmsSegmentCalculator.kt`, `SmsSender.kt`, `PendingIntentFactory.kt`, `AlarmScheduler.kt`, `NotificationHelper.kt`, `ScheduleStateMachine.kt`, `ScheduleEngine.kt`, `SmsDispatchCoordinator.kt`, `ConcurrencyAndEngineTest.kt`, `OutcomeDisplayFormatterTest.kt`, `SmsSegmentCalculatorTest.kt`
  - Verify: `./gradlew :app:testDebugUnitTest`
- [ ] **T4 (`02-02`, P1, human: ~4h / CC: ~20min)** — `Receivers, Readiness & SMS Tests` — Implement thin `SmsDispatchReceiver`, `SmsReceiptReceiver` (`exported="false"`), `ShadeActionReceiver` (`ACTION_SEND_NOW`), `DispatchWatchdogReceiver` (`CALL`-only FSI + `SMS` `+30s` timeout), `BootAndPackageReceiver` (boot-only `SENDING` sweep + skip in-flight), `ADialerApplication` `Class<*>` + coordinator wiring, `AndroidManifest.xml` (`SEND_SMS`, receivers, `adjustResize`), `ReadinessHelper` / `ReadinessScreen` (`SEND_SMS` `isRequired = false` + `findActivity()` Restricted Settings App Info fallback), and `ScheduleEngineSmsTest` + `NotificationAndRequestCodeTest`.
  - Files: `AndroidManifest.xml`, `ADialerApplication.kt`, `SmsDispatchReceiver.kt`, `SmsReceiptReceiver.kt`, `ShadeActionReceiver.kt`, `DispatchWatchdogReceiver.kt`, `BootAndPackageReceiver.kt`, `ReadinessHelper.kt`, `ReadinessScreen.kt`, `ScheduleEngineSmsTest.kt`, `NotificationAndRequestCodeTest.kt`
  - Verify: `./gradlew :app:testDebugUnitTest`
- [ ] **T5 (`03-01`, P1, human: ~4h / CC: ~20min)** — `Settings UI & Edge-to-Edge Sync` — Build `SettingsScreen` (Appearance, Defaults `0s/3s/5s` shield, Snippet CRUD, Readiness link, About/Version `BuildConfig`, `Developer Mode` switch calling `cancelActiveTestSchedules`), wire `Routes.SETTINGS`, sync `SystemBarStyle.light/dark` dynamically in `MainActivity` & `CallDispatchActivity`, and update `MainViewModel` (`ScheduleDraft` + temporary 12-arg `saveSchedule` bridge, Settings/Repeat/Filter state).
  - Files: `SettingsScreen.kt`, `MainActivity.kt`, `CallDispatchActivity.kt`, `MainViewModel.kt`, `ScheduleDraft.kt`
  - Verify: `./gradlew :app:assembleDebug` + live theme/bar check on `SM-M346B`
- [ ] **T6 (`03-02`, P1, human: ~5h / CC: ~25min)** — `Unified Editor & Homepage Repeat` — Upgrade `ScheduleEditorSheet` (`ScheduleDraft`, locked `taskType` on edit, Call-only controls hidden on SMS, `0s/3s/5s` shield, `quickOffsetMillis` chips, GSM-7/Unicode counter, snippets + quick-save, inline `SEND_SMS` banner with `findActivity()` App Info fallback), `SchedulesScreen` (unfiltered `Repeat Last`, per-card `Repeat`, `DashboardFilter` chips, channel-aware cards, AMOLED borders, Dev-Mode gated `Test 10s`), and `MainActivity` + `MainViewModel` host wiring (dropping legacy 12-arg `saveSchedule` overload).
  - Files: `ScheduleEditorSheet.kt`, `SchedulesScreen.kt`, `MainActivity.kt`, `MainViewModel.kt`
  - Verify: Interactive walkthrough on `SM-M346B`
- [ ] **T7 (`04-01`, P1, human: ~3h / CC: ~15min)** — `Clean Activity Logs & Dev Mode Gating` — Update `ScheduleEngine` / receiver trace strings via `OutcomeDisplayFormatter`, update `ExecutionLogScreen` (`Activity Logs`, `"Activity (N)"` tab label when Dev ON, `All | Calls | Messages` filter, `Developer Mode` gating of `Diagnostic Traces`, `Copy Diagnostics`, `Clear Diagnostic Traces`), wire `developerMode` into `ExecutionLogScreen` from `MainActivity`, and redact SMS `messageBody` in `buildMaskedDiagnosticsText()`.
  - Files: `ExecutionLogScreen.kt`, `ScheduleEngine.kt`, `MainActivity.kt`, `MainViewModel.kt`
  - Verify: `./gradlew :app:testDebugUnitTest` + UI inspection in Dev Mode OFF & ON
- [ ] **T8 (`05-01`, P2, human: ~2h / CC: ~15min)** — `Full Verification & Hardware QA` — Bump `versionCode = 2`, `versionName = "2.0.0"`, run `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`, `:app:lintDebug`, `:app:assembleRelease`, execute Android CLI (`android run`/`screen`/`layout`) QA on `SM-M346B`, and update `README.md`.
  - Files: `app/build.gradle.kts`, `README.md`
  - Verify: `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease`

---

## Stale Diagram Audit

- Existing `README.md` architecture tree and feature list describe v1.0 Call-only; `T8` updates `README.md` to match v2.0.

---

## Completion Summary

```text
  +====================================================================+
  |            MEGA PLAN REVIEW — COMPLETION SUMMARY                   |
  +====================================================================+
  | Mode selected        | SELECTIVE EXPANSION                         |
  | System Audit         | v1.0.0 inspected; SM-M346B API 37 connected |
  | Step 0               | D1-D9 approved, D10 skipped                 |
  | Section 1  (Arch)    | Unified CALL+SMS kernel, 0 blocking gaps    |
  | Section 2  (Errors)  | 8 error paths mapped, 0 unrescued GAPS      |
  | Section 3  (Security)| 6 threat vectors mitigated (exported=false) |
  | Section 4  (Data/UX) | Multipart async race & 8 edge cases mapped  |
  | Section 5  (Quality) | Single coordinator, formatter, & draft      |
  | Section 6  (Tests)   | 4-tier pyramid, Migration 1->2 & SMS suite  |
  | Section 7  (Perf)    | Sync prefs (0 flash), ticker & index guard  |
  | Section 8  (Observ)  | Dev Mode trace gating + SMS PII redaction   |
  | Section 9  (Deploy)  | Non-destructive Migration(1,2) on v1.0 APK  |
  | Section 10 (Future)  | Reversibility: 4/5, debt items: 0           |
  | Section 11 (Design)  | AMOLED borders + Operate UX + Version row   |
  +--------------------------------------------------------------------+
  | NOT in scope         | written (4 items: 3 TODOs, 1 skipped)       |
  | What already exists  | written                                     |
  | Dream state delta    | written                                     |
  | Error/rescue registry| 8 rows, 0 CRITICAL GAPS                     |
  | Failure modes        | 6 total, 0 CRITICAL GAPS                    |
  | TODOS.md updates     | 3 items retained from v1.0                  |
  | Scope proposals      | 5 proposed (D6-D10), 4 accepted, 1 skipped  |
  | CEO plan             | written (.planning/CEO-PLAN.md)             |
  | Outside voice        | completed (ed55fda5), all findings resolved |
  | Lake Score           | 4/4 coverage-scored questions chose 10/10   |
  | Diagrams produced    | 4 (System Arch, Data Flow, State, User Flow)|
  | Stale diagrams found | 1 (README.md tree — queued in T8)           |
  | Unresolved decisions | 0                                           |
  | Reality rows         | 7/7 rows, 0 unverified                      |
  +====================================================================+
```

## GSTACK REVIEW REPORT

| Review | Trigger | Why | Runs | Status | Findings |
|--------|---------|-----|------|--------|----------|
| CEO Review | `/plan-ceo-review` | Scope & strategy | 1 | CLEAR | 5 proposals, 4 accepted, 0 deferred |
| Outside Review | Subagent (`ed55fda5`) | Independent 2nd opinion | 1 | CLEAR (native) | 11 findings; 11 resolved; 0 unresolved |
| Spec Review | `gsd-plan-checker` (3 iterations) | Completeness, consistency, clarity, scope, feasibility | 3 | CLEAR | Iterations 1–3 findings verified fixed |
| Eng Review | `/plan-eng-review` | Architecture & tests | 0 | — | Covered by Spec + Outside Review |
| Design Review | `/plan-design-review` | UI/UX gaps | 0 | — | Covered by Section 11 + Phase 5 live `android screen` audit |

- **OUTSIDE COVERAGE:** `research` subagent (`ed55fda5`) + `gsd-plan-checker` Spec Review Iterations 1–3 (`5e396e3e`, `8756a9df`, `8b9ac34c`) completed on disk; external Codex CLI not configured in this host (native subagent coverage documented).
- **VERDICT:** CEO + SPEC + OUTSIDE TECHNICAL REVIEW CLEARED — ready for user approval to begin Phase 1 execution.

NO UNRESOLVED DECISIONS
