# Roadmap: ADialer v2.0

## Overview

ADialer v2.0 upgrades the shipped v1.0 recurring call scheduler into a unified, AMOLED-ready offline Call & SMS automation hub across 5 disciplined phases: (1) Non-destructive Room v2 migration (`androidTest` schema assets + `MigrationTestHelper`), descending History SQL fix, injectable `AppSettingsRepository`, and Material 3 Light/Dark/AMOLED `ADialerTheme`; (2) `OutcomeDisplayFormatter` + `SmsSegmentCalculator` + `SmsGateway` (`AndroidSmsSender`) + `ScheduleEngine` & `SmsDispatchCoordinator` unified CALL/SMS lifecycle + static receivers + `NotificationHelper` + `ReadinessHelper`; (3) Settings UI (Appearance, Task Defaults `0s/3s/5s` shield, Snippets CRUD, Readiness, App Version, Developer Mode), `MainActivity`/`CallDispatchActivity` edge-to-edge/splash sync, unified `Call | Message` editor (`ScheduleDraft`), and Homepage `Repeat Last` + per-card `Repeat`; (4) Clean `Activity Logs` (`All | Calls | Messages`, legacy trace sanitization, Developer Mode gating); (5) Full unit/instrumentation tests, lint/APK build, live `SM-M346B` Android CLI QA, and `README.md` v2.0 update.

## Phases

- [ ] **Phase 1: Foundation — Room v2 Migration, Settings Store & AMOLED Theme Engine** (`T1`, `T2`)
- [ ] **Phase 2: Offline SMS Scheduling Engine, Receipts, Formatting & Readiness** (`T3`, `T4`)
- [ ] **Phase 3: Settings UI, Unified Call/SMS Editor & Repeat Flows** (`T5`, `T6`)
- [ ] **Phase 4: Clean Activity Logs, Trace Sanitization & Developer Mode Gating** (`T7`)
- [ ] **Phase 5: Verification, Live Device QA (`SM-M346B`) & Release Polish** (`T8`)

## Phase Details

### Phase 1: Foundation — Room v2 Migration, Settings Store & AMOLED Theme Engine (`T1`, `T2`)
**Goal**: Upgrade Room schema safely from v1 to v2 with descending History sorting & SQL `isTest` filtering, persist user preferences with zero cold-start flash, and implement AMOLED `surfaceContainer*` + Light/Dark palettes.
**Depends on**: Nothing (first phase)
**Requirements**: `SET-02`, `THEME-02`, `THEME-03`, `HIST-01`, `HIST-02`
**Success Criteria** (what must be TRUE):
  1. `ADialerDatabase` (`version = 2`, `MIGRATION_1_2`) preserves v1.0 rows cleanly with `taskType = CALL`, `isTest = false`, SMS attempt columns, `index_schedules_isTest`, and `MigrationTestHelper` passes in `ADialerDatabaseTest` (with `androidTest` schema assets configured in `app/build.gradle.kts`).
  2. `ScheduleDao.observeAllWithAttempts(includeTests)` returns non-terminal schedules ascending by trigger time and terminal History schedules descending (`updatedAtMillis DESC, id DESC`), verified by Room instrumentation tests.
  3. `AppSettingsRepository` (`SharedPreferences` + `StateFlow`) persists `ThemeMode`, `amoledBlack`, `dynamicColor`, `developerMode`, `smsTemplates`, and task defaults (`0s/3s/5s` shield, chime, speakerphone, SIM, repeat count, interval, stop-if-answered) synchronously on cold start.
  4. `ADialerTheme` overrides `surfaceContainer*` after `dynamicDarkColorScheme` for `#000000` AMOLED contrast and exposes `LocalIsAmoled` for crisp card borders.
**Plans**: 2 plans

Plans:
- [ ] `01-01` (`T1`): Domain `ScheduleType` + SMS `CallAttemptOutcome`s, Room v2 entities (`@ColumnInfo(defaultValue)`), `MIGRATION_1_2` + `.addMigrations(MIGRATION_1_2)`, `2.json` schema, `ScheduleDao` (`observeAllWithAttempts(includeTests = false)`, `getNonTerminalTestSchedules()`) / `CallAttemptDao` (`observeHistoryRows(includeTests = false)` + `getOrphanedDialingOrEvaluatingAttempts` bridge), `RoomConverters` `ScheduleType` converters, `app/build.gradle.kts` `androidTest` schema assets, `ConcurrencyAndEngineTest` `InMemoryDb` update, and `ADialerDatabaseTest` `MigrationTestHelper` + descending order tests.
- [ ] `01-02` (`T2`): `AppSettings` / injectable `AppSettingsRepository` (`AppSettingsRepositoryTest`), `Theme.kt` (`Light`/`Dark`/`AMOLED` with `amoledBlack = false`, `dynamicColor = true` defaults + `LocalIsAmoled` + card border helper), `res/values-night/themes.xml`, and `ADialerApplication` wiring (`UiModeManager` night sync).

### Phase 2: Offline SMS Scheduling Engine, Receipts, Formatting & Readiness (`T3`, `T4`)
**Goal**: Deliver deterministic offline Dual-SIM SMS scheduling with `OutcomeDisplayFormatter`, unified `ScheduleEngine` lifecycle, `SmsDispatchCoordinator`, static `exported="false"` receivers, `+30s` fallback, SMS shade/result notifications, and `SEND_SMS` Readiness.
**Depends on**: Phase 1
**Requirements**: `SMS-01`, `SMS-02`, `SMS-03`, `SMS-04`, `SMS-05`
**Success Criteria** (what must be TRUE):
  1. `ScheduleEngine` + `AlarmScheduler` schedule `ScheduleType.SMS` via `setAlarmClock` (`KIND_SMS_DISPATCH = 8`, NO `+2s` Call watchdog), cancel SMS alarms cleanly in `cancelScheduleAlarms`, block edits during `SENDING`, cancel `+30s` `KIND_FALLBACK_TIMEOUT` when advancing, and sweep `SENDING` orphans strictly on `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` while skipping in-flight schedules on non-restart system events.
  2. `SmsDispatchCoordinator` + `AndroidSmsSender` check `SEND_SMS` before `claimForSending`, resolve `getDefaultSmsSubscriptionId()` -> active SIM fallback (with strict SIM match when explicitly chosen), use `sendTextMessage` (1-part) / `sendMultipartTextMessage` (>1-part) via API-gated `SmsManager`, and arm `+30s` fallback.
  3. `SmsDispatchCoordinator` updates `smsSentState` / `smsDeliveredState` idempotently under `smsReceiptMutex` (handling `DELIVERED`-before-`SENT`), gates `finishEvaluationAndAdvance` + notifications on `tryClaimForEvaluation`, and upgrades `SMS_SENT -> SMS_DELIVERED` in place without double-counting.
  4. `NotificationHelper` uses `OutcomeDisplayFormatter` + `CHANNEL_SMS_RESULTS` (`Send Now` broadcast action via `ShadeActionReceiver`), and `ReadinessHelper` / `ReadinessScreen` guide users through Android 13–17 Restricted Settings App Info fallback (`isRequired = false` for `SEND_SMS`).
**Plans**: 2 plans

Plans:
- [ ] `02-01` (`T3`): `OutcomeDisplayFormatter` (statuses/outcomes/actions/`TIME_SET`/permissions + tests), `SmsSegmentCalculator` (full GSM 03.38 + extension table + tests), `SmsGateway` / `AndroidSmsSender` (`smsReceiptReceiverClass: Class<*>?`), `PendingIntentFactory` (`* 20` multiplier + negative receipt codes + `Class<*>` receiver params), `AlarmScheduler` (`smsDispatchReceiverClass: Class<*>?`, `scheduleSmsDispatch`, cancel `KIND_SMS_DISPATCH`), `NotificationHelper` (`CHANNEL_SMS_RESULTS`, SMS shade `"Send Now"`), `ScheduleStateMachine` + `ScheduleEngine` (`CreateScheduleRequest` fields, `armScheduleDispatch`, `updateSchedule` `SENDING` lock, `cancelActiveTestSchedules`, `failInFlightAttemptImmediately` + `failDialingAttemptImmediately` delegate, `isProcessRestart = true` default), `SmsDispatchCoordinator`, and `ConcurrencyAndEngineTest` updates.
- [ ] `02-02` (`T4`): `AndroidManifest.xml` (`SEND_SMS`, `SmsDispatchReceiver`, `SmsReceiptReceiver`, `adjustResize`), thin receiver wrappers (`SmsDispatchReceiver`, `SmsReceiptReceiver`, `ShadeActionReceiver` `ACTION_SEND_NOW`, `DispatchWatchdogReceiver` `SMS` `+30s` branch, `BootAndPackageReceiver` boot-only `SENDING` sweep + skip in-flight), `ADialerApplication` `Class<*>` + coordinator wiring, `ReadinessHelper` / `ReadinessScreen` `SEND_SMS` (`isRequired = false`) + Restricted Settings `findActivity()` App Info fallback, and `ScheduleEngineSmsTest` + `NotificationAndRequestCodeTest`.

### Phase 3: Settings UI, Unified Call/SMS Editor & Repeat Flows (`T5`, `T6`)
**Goal**: Deliver `SettingsScreen`, dynamic edge-to-edge `SystemBarStyle` syncing, unified `Call | Message` editor (`ScheduleDraft`) with quick time chips & snippets, and Homepage `"Repeat Last"` + per-card `"Repeat"`.
**Depends on**: Phase 1, Phase 2
**Requirements**: `SET-01`, `SET-03`, `SET-04`, `THEME-01`, `THEME-04`, `SMS-06`, `SMS-07`, `REPEAT-01`, `REPEAT-02`, `REPEAT-03`, `DEV-01`, `DEV-02`
**Success Criteria** (what must be TRUE):
  1. `SettingsScreen` provides Theme (`System/Light/Dark`, `AMOLED`, `Dynamic Color`), Task Defaults (`0s/3s/5s` shield, chime, speakerphone, SIM, repeat count, interval, stop-if-answered), Custom SMS Snippets CRUD, Device Readiness link, About / Version (`BuildConfig.VERSION_NAME` & `VERSION_CODE`), and `Developer Mode` switch (default `OFF`, auto-cancelling active `isTest` tasks when disabled).
  2. `MainActivity` and `CallDispatchActivity` compute initial `darkTheme` synchronously before `enableEdgeToEdge` and update `SystemBarStyle.light/dark` inside `LaunchedEffect(darkTheme)`.
  3. `ScheduleEditorSheet` accepts `ScheduleDraft`, locks `taskType` when editing, hides Call-only toggles when `SMS`, displays GSM-7/Unicode segment counts & tappable snippets (+ "+ Save" quick action) in `Message` mode, shows inline `SEND_SMS` Readiness banner with App Info fallback when missing, and offers full-second `quickOffsetMillis` chips (`+1m`, `+5m`, `+15m`, `+1h`, plus `+10s` in Dev Mode).
  4. `SchedulesScreen` shows unfiltered `"Repeat Last"` banner, `DashboardFilter` (`All | Calls | Messages | Active | Waiting | Paused | Attention Needed | History`), channel-aware `ScheduleCard`s (`"Sending"` vs `"Dialing"`, `"messages"` vs `"calls"`) with `"Repeat"` on every card, AMOLED card borders, and `"Test 10s"` UI gated strictly behind `developerMode`.
**Plans**: 2 plans

Plans:
- [ ] `03-01` (`T5`): `SettingsScreen` (Appearance, Defaults `0s/3s/5s`, Snippet CRUD, Readiness, About/Version, Developer Mode), `MainActivity` & `CallDispatchActivity` synchronous + `LaunchedEffect` `SystemBarStyle.light/dark` wiring, and `MainViewModel` (`ScheduleDraft` + temporary 12-arg `saveSchedule` bridge, Settings/Repeat/Filter state).
- [ ] `03-02` (`T6`): Unified `ScheduleEditorSheet` (`ScheduleDraft`, `Call | Message`, `0s/3s/5s` shield, `quickOffsetMillis` chips, segment counter, snippets, inline `SEND_SMS`), upgraded `SchedulesScreen` (`Repeat Last`, per-card `"Repeat"`, `DashboardFilter` chips, AMOLED borders, `Developer Mode`-gated `Test 10s`), and `MainActivity` + `MainViewModel` host wiring (removing legacy overload).

### Phase 4: Clean Activity Logs, Trace Sanitization & Developer Mode Gating (`T7`)
**Goal**: Eliminate all underscore leaks across live and legacy logs, filter `isTest` entries cleanly in SQL, and present a clean consumer Activity Logs screen by default with Developer Mode gating debug traces.
**Depends on**: Phase 2, Phase 3
**Requirements**: `LOG-01`, `LOG-02`, `LOG-03`, `DEV-03`
**Success Criteria** (what must be TRUE):
  1. `ExecutionLogScreen` displays `"Activity Logs"` with `All | Calls | Messages` `FilterChip` bar, clean humanized outcomes (`OutcomeDisplayFormatter`, zero underscores), and AMOLED card borders.
  2. When `developerMode == false`, `PrimaryTabRow`, `Diagnostic Traces`, `Copy Diagnostics`, `Clear Diagnostic Traces`, and `isTest` quick-test rows are hidden.
  3. When `developerMode == true`, `"Activity (N)"` + `Diagnostic Traces` tabs (underscore-sanitized on both live and legacy SQLite rows!) and `Copy Diagnostics` (masking phone numbers and redacting SMS bodies) are accessible.
**Plans**: 1 plan

Plans:
- [ ] `04-01` (`T7`): `ScheduleEngine` clean trace emission, `OutcomeDisplayFormatter` legacy token sanitization coverage, `ExecutionLogScreen` (`Activity Logs`, `"Activity (N)"` tab label when Dev ON, `All | Calls | Messages` filter, `Developer Mode` tab/action gating), `MainActivity` `developerMode` log wiring, and `MainViewModel.buildMaskedDiagnosticsText()` SMS body redaction.

### Phase 5: Verification, Live Device QA (`SM-M346B`) & Release Polish (`T8`)
**Goal**: Verify all automated tests, Room migration, lint, and release APK build, then verify every screen and flow live on the connected Samsung Galaxy M34 (`SM-M346B`, Android 17) using Android CLI and ADB.
**Depends on**: Phase 4
**Requirements**: All v2.0 requirements verified end-to-end
**Success Criteria** (what must be TRUE):
  1. `./gradlew :app:testDebugUnitTest` passes 100% (existing 24 tests + new v2.0 tests).
  2. `./gradlew :app:connectedDebugAndroidTest` passes on `SM-M346B` (verifying `Migration(1, 2)` and descending History query).
  3. `./gradlew :app:lintDebug :app:assembleDebug :app:assembleRelease` succeeds cleanly (`versionCode = 2`, `versionName = "2.0.0"`).
  4. `android run`, `android screen`, `android layout`, and `adb` confirm Light, Dark, Pure Black AMOLED, Settings, Call/SMS scheduling, Repeat Last/Selected, Descending History, and Clean Activity Logs vs Developer Mode on `SM-M346B`.
**Plans**: 1 plan

Plans:
- [ ] `05-01` (`T8`): Version bump (`2` / `"2.0.0"`), full unit & `MigrationTestHelper` instrumentation tests, lint & APK builds, live `SM-M346B` QA with `android` CLI screenshots/layout dumps, and `README.md` update.

## Progress

| Phase | Plans Complete | Status | Completed |
|-------|----------------|--------|-----------|
| 1. Foundation — Migration, Settings & AMOLED Theme | 0/2 | Not started | - |
| 2. Offline SMS Engine, Receipts, Formatting & Readiness | 0/2 | Not started | - |
| 3. Settings UI, Unified Editor & Repeat Flows | 0/2 | Not started | - |
| 4. Clean Activity Logs & Developer Mode Gating | 0/1 | Not started | - |
| 5. Verification, Live Device QA & Release Polish | 0/1 | Not started | - |
