# State: ADialer

## Project Reference

See: `.planning/PROJECT.md` (updated 2026-12-05)

**Core value:** Reliably trigger scheduled recurring carrier phone calls with a 3-second Cancel Shield across modern Android lockscreens and OEM restrictions.
**Current focus:** Phase 2 — AlarmClock Engine & Telecom Dispatch Bridge

## Current Position

- **Phase 1:** Complete (19/19 JVM unit tests passing; Room 2.8.5 schema `1.json` exported via KSP 2.3.15).
- **Phase 2:** In progress (AlarmScheduler, BAL Creator Opt-In, Watchdog, CallDispatchActivity, CallPlacer Dual-SIM, BootAndPackageReceiver).
