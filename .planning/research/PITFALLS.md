# Pitfalls Research: ADialer v2.0

1. **Missing Room Migration**: `com.adialer.app` v1.0.0 is already installed on target `SM-M346B`. Bumping to v2 without `Migration(1, 2)` crashes on upgrade. Always implement `Migration(1, 2)` and test with `ADialerDatabaseTest`.
2. **AMOLED Invisible Cards**: Material 3 `Card` uses `surfaceContainerLow`; leaving it at default gray ruins pure black, while making all containers `#000000` makes cards invisible. Use `#000000` canvas + `#0D0D0D`/`#161616` containers + subtle `outlineVariant` borders.
3. **Stale Status Bar Icon Contrast**: `enableEdgeToEdge()` once in `onCreate` leaves dark icons on AMOLED dark or white icons on Light when switching themes inside the app. Re-apply `SystemBarStyle.auto(..., detectDark = { isDark })` in `LaunchedEffect(isDark)`.
4. **Multipart SMS Callback Races & Non-Delivery**: Carriers often delay or omit `SMS_DELIVERED`. Advance recurring schedule on `SMS_SENT`, upgrade to `SMS_DELIVERED` idempotently later, and protect missing `SMS_SENT` callbacks with a `+30s` `ACTION_FALLBACK_TIMEOUT`.
5. **Android 13–17 Sideload `SEND_SMS` Restriction**: Sideloaded apps get `SEND_SMS` blocked until user enables `Allow restricted settings`. Surface inline guidance in `ScheduleEditorSheet` and `ReadinessScreen` without turning Call-only status red.
6. **Legacy Diagnostic Rows with Underscores**: Existing SQLite `diagnostic_logs` rows from v1.0 contain `ANSWERED_LIKELY` / `COMPLETED_ANSWERED`. Format both new traces AND tokenize-replace legacy rows on read.
7. **SMS Body Leakage in Diagnostics**: `buildMaskedDiagnosticsText()` masks phone numbers but would leak private SMS text unless `messageBody` is explicitly redacted/omitted.
