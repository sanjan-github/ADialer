# State: ADialer

## Project Reference

See: `.planning/PROJECT.md` (updated 2026-12-05)

**Core value:** Reliably trigger scheduled recurring carrier phone calls with a 3-second Cancel Shield across modern Android lockscreens and OEM restrictions.
**Current focus:** Phase 3 — Call Monitor, Hybrid CallLog & Shade Controls

## Current Position

- **Phase 1:** Complete (`3d3c2be`).
- **Phase 2:** Complete (AlarmScheduler, BAL Creator Opt-In, Watchdog, CallDispatchActivity, Dual-SIM CallPlacer, BootAndPackageReceiver).
- **Phase 3:** In progress (`CallMonitorService`, `SpeakerphoneController`, `CallLogHelper`, `PhoneStateFallbackReceiver`, `ShadeActionReceiver`, concurrency race tests).
