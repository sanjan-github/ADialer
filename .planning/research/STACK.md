# Stack Research: ADialer v2.0

- **Existing Core (Retain):** Kotlin `2.2.10`, AGP `9.4.1`, Compose BOM `2026.02.01`, Material 3 `1.4.0`, Navigation Compose `2.10.2`, Room `2.8.5` (KSP `2.3.15`), JUnit `4.13.2`, `kotlinx-coroutines-test`, AndroidX Test Runner `1.6.2`.
- **No Unnecessary Dependencies Added:**
  - Settings & Theme persistence uses Android SDK `SharedPreferences` wrapped in `AppSettingsRepository` (`StateFlow<AppSettings>`) instead of adding DataStore/Proto overhead, guaranteeing synchronous frame-0 read (zero startup theme flash) across `MainActivity` and `CallDispatchActivity`.
  - SMS scheduling uses built-in `android.telephony.SmsManager`, `android.telephony.SubscriptionManager`, `AlarmManager.setAlarmClock`, and static manifest `BroadcastReceiver`s (`goAsync()` + Room transaction).
- **Manifest & Window Flags:**
  - Add `<uses-permission android:name="android.permission.SEND_SMS" />`.
  - Add `android:windowSoftInputMode="adjustResize"` on `MainActivity` per Google `edge-to-edge` skill.
  - Register `SmsDispatchReceiver` and `SmsReceiptReceiver` with `android:exported="false"`.
