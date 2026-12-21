# Project Research Summary: ADialer v2.0

**Synthesized from:** GitHub OSS inspection (`JunkFood02/Seal`, `T8RIN/ImageToolbox`, `zhanghai/ComposePreference`, `FossifyOrg/Messages`, `octoshrimpy/quik`), Google official Android skills (`edge-to-edge`, `android-intent-security`, `android-permissions-security`, `jetpack-compose-performance`, `testing-setup`), and live `adb` inspection of connected `SM-M346B` (Android 17 / API 37).

## Key Findings

1. **AMOLED Pure Black in Material 3 (`1.4.0`)**: Simply setting `background = Color.Black` and `surface = Color.Black` fails on Compose M3 cards because M3 cards and sheets read `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, and `surfaceContainerHighest`. `dynamicDarkColorScheme(context).copy(...)` must override all `surfaceContainer*` tokens with stepped dark grays (`#000000` canvas, `#0D0D0D` cards, `#141414` sheets, `#1D1D1D` elevated, `#262626` highest) + `outlineVariant = #2C2C2E` card borders and dynamic `SystemBarStyle.light/dark` inside `LaunchedEffect(darkTheme)`.
2. **Offline SMS Scheduling (`SmsManager`)**:
   - `SmsManager.getDefault()` fails or triggers `"Ask every time"` ambiguities on Dual-SIM devices (`INVALID_SUBSCRIPTION_ID`). Always resolve via `SubscriptionManager.activeSubscriptionInfoList` -> `SmsManager.createForSubscriptionId(subId)` (API 31+) / `getSmsManagerForSubscriptionId(subId)` (API 26–30).
   - Multi-part texts (`divideMessage` -> `sendMultipartTextMessage`) fire N separate `SMS_SENT` and `SMS_DELIVERED` broadcasts. Receivers must be statically declared (`android:exported="false"`), use `FLAG_IMMUTABLE`, collision-free negative `requestCode`s + unique `adialer://sms/...` URIs, and an idempotent part-state tracker (`P/S/F/D`) under a mutex/transaction so partial failures and duplicate broadcasts are safe and delayed delivery reports never stall recurring schedules.
   - `SEND_SMS` on sideloaded Android 13–17 APKs is hard-restricted; `ReadinessHelper` must surface it clearly with the App Info -> `Allow restricted settings` flow without breaking Call-only users' readiness status.
3. **Zero-Flash Settings Storage**: Using synchronous `SharedPreferences` backed by a reactive `MutableStateFlow<AppSettings>` in `AppContainer` avoids adding DataStore dependencies and prevents a frame-1 light/dark flash on launch in both `MainActivity` and `CallDispatchActivity`.
4. **Database & History Ordering**: `ScheduleDao.observeAllWithAttempts()` currently sorts terminal rows ascending (`COALESCE(nextTriggerAtMillis, updatedAtMillis) ASC`). Splitting the `ORDER BY` into ascending `nextTriggerAtMillis` for active/waiting/paused rows and descending `updatedAtMillis` for terminal history fixes homepage order cleanly. `Migration(1, 2)` is required because `com.adialer.app` v1.0.0 is already installed on the target device.

## Implications for Roadmap

- **Phase 1**: Lock Data/Theme/Settings foundations (`AppSettingsRepository`, `Theme.kt` AMOLED, `ADialerDatabase` `Migration(1, 2)`, `ScheduleDao` descending history).
- **Phase 2**: Build & test the offline SMS dispatch/receipt engine (`SmsSender`, `SmsDispatchReceiver`, `SmsReceiptReceiver`, `ScheduleEngine`, `NotificationHelper`, `ReadinessHelper`).
- **Phase 3**: Build Settings UI, unified `Call | Message` Editor with Quick Time Chips & SMS Snippets, and Homepage `Repeat Last` + per-card `Repeat`.
- **Phase 4**: Deliver `OutcomeDisplayFormatter` (zero underscores everywhere), `Developer Mode` gating for testing logs/`Test 10s`, and clean Activity Logs.
- **Phase 5**: Full JVM + Room instrumentation migration tests + live `android` CLI / `adb` device QA on `SM-M346B` (Android 17) across all themes and flows.
