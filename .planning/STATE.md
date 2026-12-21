# Session State: ADialer v2.0

## Project Reference

See: `.planning/PROJECT.md` (updated 2026-12-07)

**Core value:** Every scheduled call or SMS must fire deterministically on time — even across Doze mode, screen lock, dual-SIM configurations, and device reboots — with zero cloud dependency and zero leaked PII.
**Current focus:** ADialer v2.0.0 implementation complete and verified (`versionCode = 2`, `versionName = "2.0.0"`).

## Position
- **Milestone:** v2.0
- **Phase:** Phase 1–5 Complete (`T1`–`T8`)
- **Status:** Verified green across 36 JVM unit tests, 4 `ADialerDatabaseTest` instrumentation tests on `SM-M346B` (Android 17), `:app:lintDebug`, and `:app:assembleRelease`. Debug APK installed on `RZCW82182GR`. Interactive screen walkthrough pending device unlock (`Use fingerprint or draw pattern` keyguard active during `android layout`).
