# Requirements: ADialer v2.0

**Defined:** 2026-12-07
**Core Value:** Every scheduled call or SMS must fire deterministically on time — even across Doze mode, screen lock, dual-SIM configurations, and device reboots — with zero cloud dependency and zero leaked PII.

## v2.0 Requirements

### Settings & Preferences (`SET`)
- [ ] **SET-01**: User can navigate to `SettingsScreen` from the homepage TopAppBar gear button.
- [ ] **SET-02**: User preferences (`AppSettings`) persist offline across restarts with zero startup theme flash (`AppSettingsRepository` via synchronous `SharedPreferences` + `StateFlow`).
- [ ] **SET-03**: User can configure default task settings (Cancel Shield `0s`/`3s`/`5s`, pre-call chime, auto-speakerphone, default SIM, default repeat count, default interval, default stop-if-answered) applied automatically when creating new schedules.
- [ ] **SET-04**: User can open Device Readiness from Settings, manage custom SMS snippets, and view app version metadata (`BuildConfig.VERSION_NAME` & `VERSION_CODE`).

### Theme & AMOLED Appearance (`THEME`)
- [ ] **THEME-01**: User can switch theme mode between `System`, `Light`, and `Dark` live from Settings without restarting the app.
- [ ] **THEME-02**: User can enable `Pure Black (AMOLED)` mode for dark themes (`#000000` canvas/surface, stepped `#0D0D0D`/`#141414`/`#1D1D1D`/`#262626` containers, `outlineVariant = #2C2C2E` card borders, `#E6E6EA` text).
- [ ] **THEME-03**: User can toggle `Material You Dynamic Color` on Android 12+ (`Build.VERSION_CODES.S`+) and fall back cleanly to ADialer's curated palette.
- [ ] **THEME-04**: Both `MainActivity` and lockscreen `CallDispatchActivity` honor the selected theme, avoid cold-start white flash (`values-night/themes.xml` + `UiModeManager`), and update status/navigation bar icon contrast dynamically (`SystemBarStyle`).

### Message Scheduling (`SMS`)
- [ ] **SMS-01**: User can create and edit scheduled SMS tasks (`ScheduleType.SMS`, locked during edit) with phone/contact selection, message text, start date/time (plus exact `+1m`, `+5m`, `+15m`, `+1h` quick start chips), repeat count `N`, interval `Δt`, and SIM selection (`SIM 1`, `SIM 2`, `System Default`).
- [ ] **SMS-02**: Scheduled SMS dispatches silently in the background via `AlarmManager.setAlarmClock` -> `SmsDispatchReceiver` (`goAsync()`) -> `SmsDispatchCoordinator` -> `AndroidSmsSender` (`createForSubscriptionId` on API 31+ / `getSmsManagerForSubscriptionId` on API 26–30, resolving `getDefaultSmsSubscriptionId()` -> active SIM fallback, `sendTextMessage` for 1-part / `sendMultipartTextMessage` for >1-part).
- [ ] **SMS-03**: SMS execution tracks `SMS_SENT` and `SMS_DELIVERED` carrier callbacks idempotently per multipart index via static `android:exported="false"` `SmsReceiptReceiver` (`smsSentState` & `smsDeliveredState` strings), advancing on `SMS_SENT`, upgrading `SMS_SENT -> SMS_DELIVERED` in place, and falling back via `+30s` `ACTION_FALLBACK_TIMEOUT`.
- [ ] **SMS-04**: Scheduled SMS displays ongoing countdown shade controls (`Send Now` via broadcast `ShadeActionReceiver`, `Skip Next`, `Stop`) and a dedicated `CHANNEL_SMS_RESULTS` completion/error notification (`openReadiness = false`).
- [ ] **SMS-05**: `ReadinessHelper` & `ReadinessScreen` check `SEND_SMS` separately from required Call permissions, open `App Info` automatically when sideload Restricted Settings silently blocks `RequestPermission`, and `ScheduleEditorSheet` shows an inline `SEND_SMS` banner with Restricted Settings tip in `Message` mode.
- [ ] **SMS-06**: SMS composer displays live pure-Kotlin GSM 03.38 (including 2-septet extension chars `^{}\[~]|€`) vs UCS-2 character and multipart segment counts (`160/153` vs `70/67`).
- [ ] **SMS-07**: SMS composer provides tappable Quick SMS Snippets (built-in presets + user-saved custom snippets persisted in `AppSettingsRepository`).

### Task Repeating (`REPEAT`)
- [ ] **REPEAT-01**: Homepage displays a `"Repeat Last"` quick banner for the most recent visible task (`maxByOrNull { createdAtMillis }`) launching a pre-filled editor as a new schedule (`editingId = null`).
- [ ] **REPEAT-02**: Every schedule card on the homepage (including History items) offers a `"Repeat"` action cloning that selected task's `ScheduleDraft` (with fresh future start time `now + 2m`, validating saved SIM against `availableSims`).
- [ ] **REPEAT-03**: `ScheduleEditorSheet` quick start-time chips (`+1m`, `+5m`, `+15m`, `+1h`, and `+10s` when Developer Mode is ON) retain exact seconds at Save time so repeating a task takes 2 taps.

### Clean Logs & Formatting (`LOG`)
- [ ] **LOG-01**: Every `CallAttemptOutcome` (Call & SMS) and `ScheduleStatus` maps via `OutcomeDisplayFormatter` to a clean human-readable label with zero underscores in cards, notifications, and Activity Logs.
- [ ] **LOG-02**: Both newly written diagnostic traces and legacy v1.0 `diagnostic_logs` rows (including enum, action, and permission constants) render without raw underscore tokens.
- [ ] **LOG-03**: Activity Logs screen (`ExecutionLogScreen`) provides `All`, `Calls`, and `Messages` `FilterChip` filtering (via SQL `taskType` projection) and redacts phone numbers + SMS message bodies in `buildMaskedDiagnosticsText()`.

### Homepage History Ordering (`HIST`)
- [ ] **HIST-01**: `ScheduleDao.observeAllWithAttempts()` orders non-terminal schedules (`ACTIVE`, `ATTENTION_NEEDED`, `PAUSED`) by status priority and `nextTriggerAtMillis ASC`, and terminal History schedules (`COMPLETED_ALL`, `COMPLETED_ANSWERED`, `CANCELLED`) by `updatedAtMillis DESC, id DESC`.
- [ ] **HIST-02**: Homepage `All` and `History` views display the newest completed/cancelled tasks first, verified by Room instrumentation tests.

### Developer Mode & Testing Log Gating (`DEV`)
- [ ] **DEV-01**: Settings includes a `"Developer Mode"` switch defaulting to `OFF` (which also cancels any in-flight `isTest` schedules when toggled `OFF` so no silent ghost alarms fire).
- [ ] **DEV-02**: When Developer Mode is `OFF`, homepage hides `"Test 10s"` FAB/empty-state buttons, `ScheduleEditorSheet` hides `"Test in 10s"` / `+10s`, and `isTest` quick-test schedules/attempts are excluded in SQL from Homepage History and Activity Logs.
- [ ] **DEV-03**: When Developer Mode is `OFF`, Logs screen hides the internal `Diagnostic Traces` tab, `Copy Diagnostics`, and `Clear Diagnostic Traces`, rendering a clean single-feed **Activity Logs** screen; turning Developer Mode `ON` reveals all debug tools.

## Traceability

| Requirement | Phase | Plan | Status |
|-------------|-------|------|--------|
| SET-02, HIST-01, HIST-02 | Phase 1 | `01-01`, `01-02` | Pending |
| THEME-02, THEME-03 | Phase 1 | `01-02` | Pending |
| SMS-01, SMS-02, SMS-03, SMS-04, SMS-05 | Phase 2 | `02-01`, `02-02` | Pending |
| SET-01, SET-03, SET-04, THEME-01, THEME-04 | Phase 3 | `03-01` | Pending |
| SMS-06, SMS-07, REPEAT-01, REPEAT-02, REPEAT-03, DEV-01, DEV-02 | Phase 3 | `03-01`, `03-02` | Pending |
| LOG-01, LOG-02, LOG-03, DEV-03 | Phase 4 | `04-01` | Pending |
| All v2.0 E2E & Hardware QA (`SM-M346B`) | Phase 5 | `05-01` | Pending |

**Coverage:**
- v2.0 requirements: 25 total
- Mapped to phases: 25
- Unmapped: 0

---
*Requirements defined: 2026-12-07*
*Last updated: 2026-12-07 after Spec & Technical Review Revision 2*
