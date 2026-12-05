# State: ADialer

## Project Reference

See: `.planning/PROJECT.md` (updated 2026-12-05)

**Core value:** Reliably trigger scheduled recurring carrier phone calls with a 3-second Cancel Shield across modern Android lockscreens and OEM restrictions.
**Current focus:** v1.0 Implementation Complete — ready for Android Studio build & phone sideload testing.

## Current Position

- **Phase 1:** Complete (`3d3c2be`) — Build scaffold, Room `2.8.5` schema, pure-Kotlin domain.
- **Phase 2:** Complete (`f54663c`) — `AlarmScheduler`, Creator BAL opt-in, Watchdog, `CallDispatchActivity`, Dual-SIM `CallPlacer`, `BootAndPackageReceiver`.
- **Phase 3:** Complete (`6592e3f`) — `CallMonitorService` (`specialUse`), `CallLogHelper`, `PhoneStateFallbackReceiver`, `ShadeActionReceiver`, concurrency race tests.
- **Phase 4:** Complete (`de7962f`) — Material 3 Expressive UI, `ScheduleEditorSheet`, `ReadinessScreen`, 2-tab `ExecutionLogScreen`.
- **Phase 5:** Complete (`2f43a4e`, `84ea732`) — 24/24 JVM unit tests, 1/1 `ADialerDatabaseTest` on physical `SM-M346B` (Android 17), `lintDebug`, signed `app-debug.apk` & `app-release.apk`, and [README.md](../README.md) runbook.
