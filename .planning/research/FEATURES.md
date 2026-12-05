# Feature Research & GitHub Benchmark: ADialer

## Open-Source GitHub Benchmarks Inspected

1. **`rrsaikat/AutoCallScheduler`** (Kotlin)
   - *Good:* Simple date/time picker flow, `ACTION_CALL` intent trigger, `ViewModel` + `LiveData` separation.
   - *Flaws to avoid:* Uses in-memory `RTimer` (`TimerTask`) that dies when OS kills the app; zero reboot recovery; no recurring intervals; no Android 14+ BAL handling.
2. **`gangulwar/Android-Call-Scheduler`** (Java)
   - *Good:* Minimal contact + time UI footprint.
   - *Flaws to avoid:* Single-activity prototype without persistent DB, recurring loops, or lockscreen launch protection.
3. **`artemkaxboy/autoredial-ce`** (Java/Kotlin)
   - *Good:* Solves real busy-line redialing; polls `CallLog.Calls` with `500ms` delay + `20 × 250ms` retries (`TaskGetCallInfo.java`) to overcome the OS CallLog write race; ongoing notification with `Stop` and `Call Now` actions (`Redialing.kt`); dual-SIM support (`dsim/`).
   - *Flaws to avoid:* Uses deprecated `AsyncTask` and `java.util.Timer`; builds raw SQL string concatenation (`Calls.NUMBER + " LIKE '" + number + "'"` — crash/injection bug); uses `0` PendingIntent flags (crashes on API 31+); relies on legacy background `startActivity` (blocked on Android 10–17).
4. **`FossifyOrg/Phone` (`Simple-Dialer`)** (Kotlin)
   - *Good:* Clean `TelecomManager.getCallCapablePhoneAccounts()` + `EXTRA_PHONE_ACCOUNT_HANDLE` dual-SIM handling; Material You theming; privacy-first offline model.

## Feature Matrix for ADialer v1 (Selective Expansion)

### Table Stakes (Must Work Flawlessly)
- Manual phone number input + System Contacts picker (`READ_CONTACTS` or `ActivityResultContracts.PickContact()` — note: `PickContact()` + querying `Phone.CONTENT_URI` needs `READ_CONTACTS` for direct number retrieval or `ContactsContract.CommonDataKinds.Phone.CONTENT_URI` with `PickContact`!).
- Date + Time selector (future validation, clear local timezone display).
- Recurring Call Count (`N >= 1`, including `1` for one-shot or `N` for multi-call sequence) + Interval (`Δt` with `sec / min / hr / day` units).
- Guaranteed scheduled call execution when unlocked, locked, backgrounded, or after phone reboot.
- Active schedule list with toggle ON/OFF, Edit, Delete, and Next Run countdown.

### Accepted v1 Selective Expansions (D2–D9)
- **Hybrid Stop Policy (`D2`):** Per-schedule switch between `"Always call N times"` and `"Stop early if answered"` (checks `CallLog.Calls.DURATION > 0` after `IDLE` + always offers instant manual Stop).
- **3-Second Cancel Shield (`D3`):** Full-screen wake-capable `CallDispatchActivity` showing Contact, Number, Attempt `k/N`, SIM badge, 3s countdown ring, `[Call Now]`, `[Skip]`, `[Cancel Sequence]` (plus optional toggle for 0s instant mode if user disables shield per schedule).
- **Dual-SIM Binding (`D5`):** Select `SIM 1`, `SIM 2`, or `System Default` per schedule to prevent OS SIM-picker dialogs from stalling unattended calls.
- **Pre-Call Alert Chime + Auto-Speakerphone (`D6`):** Brief chime/vibration during the 3s countdown + optional speakerphone toggle once `OFFHOOK`.
- **10-Second Quick Test Trigger (`N=1`) + Quick Preset Chips (`D7`):** One-tap `"Test in 10s"` trigger (`N = 1` default with explicit `"Places real call"` banner) + quick interval chips (`10s`, `30s`, `1m`, `5m`, `15m`, `1h`, `1d`) and quick count presets (`1`, `3`, `5`, `10`).
- **OEM Battery & Sideload Readiness Checklist (`D8`):** Live permission matrix (`CALL_PHONE`, `READ_CONTACTS`, `READ_PHONE_STATE`, `READ_CALL_LOG`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `IGNORE_BATTERY_OPTIMIZATIONS`, optional `SYSTEM_ALERT_WINDOW`), OEM-aware instructions (`Samsung`, `Xiaomi`, `OnePlus/Oppo/Realme`, `Pixel`), and Android 13–16 `"Allow restricted settings"` 3-dot guide.
- **Live Shade Notification Controls (`D9`):** Persistent notification while waiting or calling with `[Call Now]`, `[Skip Next]`, `[Stop Sequence]`.
- **Local Call Attempt & Diagnostic Log (`D1`):** Per-schedule attempt history using canonical outcomes (`PENDING`, `DIALING`, `EVALUATING`, `ANSWERED_LIKELY`, `UNANSWERED_OR_BUSY`, `UNKNOWN_CALL_LOG`, `SKIPPED`, `CANCELLED_BY_USER`, `FAILED_BUSY_LINE`, `FAILED_TELECOM`, `FAILED_PERMISSION`) with exact timestamp, CallLog duration, and failure diagnostics.

### Deferred to v2 (`TODOS.md`) / Out of Scope
- `RoleManager.ROLE_DIALER` + `InCallService` default dialer mode (exact real-time `Call.STATE_ACTIVE` vs `STATE_DIALING`).
- Home screen widget, calendar weekday recurrence (`Mon/Wed/Fri`), CSV bulk contact import.
