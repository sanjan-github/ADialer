# Phase 3 Summary: Call Monitor, Hybrid CallLog & Shade Controls

**Status:** Complete
**Executed:** 2026-12-05

## Delivered
- **Foreground Call Monitor (`CallMonitorService`, `SpeakerphoneController`):** Declared `specialUse` FGS with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, `SDK_INT >= 34` `startForeground` gate, `sawOffhook == true` guard, `15s` `OFFHOOK` timeout watchdog, best-effort `AudioManager.setCommunicationDevice()` (API 31+) / `isSpeakerphoneOn` (API 26–30) with `IDLE` cleanup, and `isMonitoringAttempt(attemptId)` live tracking.
- **Fallback & CallLog Polling (`PhoneStateFallbackReceiver`, `CallLogHelper`):** Manifest `PHONE_STATE` fallback runs immediately when `!isMonitoringAttempt(attemptId)` (no `>5s` gap), sharing Room's atomic `DIALING -> EVALUATING` lock. `CallLogHelper` runs parameterized SQL queries (`DATE >= placedAtMillis - 1_500L`), `Calls._ID` deduplication, and `PhoneNumberUtils.compare`.
- **Trampoline-Free Shade Controls (`ShadeActionReceiver`, `NotificationHelper`):** Persistent chronometer countdown (`Call Now` direct Activity, `Skip Next`, `Stop Sequence`).
- **Concurrency & Instrumentation Verification (`ConcurrencyAndEngineTest`, `ADialerDatabaseTest`):** Added `TransactionRunner` enabling real `ScheduleEngine` JVM race testing across `MonitorService` vs `PhoneStateFallbackReceiver` vs `Shade Stop` and boot orphan sweeping.

## Verification
- `:app:testDebugUnitTest` and `:app:compileDebugAndroidTestKotlin` passed cleanly (`BUILD SUCCESSFUL`).
