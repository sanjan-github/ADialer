<!-- GSD:project-start source:PROJECT.md -->

## Project

**ADialer**

ADialer is an offline-first native Android application (Kotlin + Jetpack Compose + Material 3 Expressive) that lets you pick or enter any contact, choose a start date and time, set the number of recurring calls (`N`) and interval (`Δt`), and automatically place real carrier phone calls on that predetermined schedule — even when the phone is locked or in the background. It is built for personal sideloaded APK installation and real-device reliability across modern Android (API 26–37 / Android 8–17).

**Core Value:** When a scheduled time arrives, ADialer reliably wakes the phone, guards against accidental calls with a 3-second Cancel Shield (plus pre-call alert chime), and automatically initiates the carrier phone call on schedule across all `N` recurring attempts.

### Constraints

- **Platform:** Native Android Kotlin (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`), Jetpack Compose, zero proprietary cloud SDKs.
- **Build System:** AGP `9.4.1` built-in Kotlin (`com.android.application`, no `org.jetbrains.kotlin.android`, KSP `2.3.15` with `RoomSchemaArgProvider` instead of `kapt` for Room `2.8.5`), `JvmTarget.JVM_17`, signed debug/release APKs.
- **Testing:** Offline JVM unit tests (state machine, interval math, validation, call-log evaluation, concurrency interleavings) + Room instrumentation tests + real APK build (`assembleDebug` / `assembleRelease` debug-signed) ready for Android Studio & phone sideloading.
<!-- GSD:project-end -->

<!-- GSD:stack-start source:research/STACK.md -->

## Technology Stack

## Core Toolchain (AGP 9.x Built-in Kotlin Rules)

| Layer | Choice | Version | Verification / Rationale |
|-------|--------|---------|--------------------------|
| **Gradle Wrapper** | Gradle | `9.6.0` | Verified in `~/.gradle/wrapper/dists/gradle-9.6.0-bin` |
| **Build Plugin** | `com.android.application` (AGP) | `9.4.1` | Verified in cache; bundles Kotlin `2.2.10` (`gradle-9.4.1.pom`). **CRITICAL:** Do NOT apply `org.jetbrains.kotlin.android` under AGP 9! |
| **Compose Compiler** | `org.jetbrains.kotlin.plugin.compose` | `2.2.10` | Matches AGP 9.4.1's bundled Kotlin `2.2.10` (cached locally) |
| **Annotation Processor** | `com.google.devtools.ksp` | `2.3.15` | Verified latest decoupled KSP on Maven Central; `kapt` breaks under AGP 9 built-in Kotlin |
| **SDK Targets** | `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37` | API 26–37 | `android-37.0` verified on disk; `targetSdk = 36` uses Android 16 edge-to-edge & adaptive layout rules cleanly |
| **JVM Target** | `JavaVersion.VERSION_17` / `JvmTarget.JVM_17` | JDK 17 bytecode | Set via `android.compileOptions` AND `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }` (never emit Java 25 classfiles from JBR 25) |
| **Signing Config** | Personal debug / local release debug-signed | `signingConfigs.debug` | Ensures both `assembleDebug` and test `assembleRelease` APKs are signed and sideload-installable |
## UI & State Stack
- **Jetpack Compose BOM:** `androidx.compose:compose-bom:2026.02.01` (cached locally)
- **Material 3:** `androidx.compose.material3:material3` (`1.4.0` cached locally: Dynamic Color, modal `DatePicker`/`TimePicker`, tonal surfaces)
- **Icons & Edge-to-Edge:** `androidx.compose.material:material-icons-extended`, `androidx.activity:activity-compose:1.8.2` (`enableEdgeToEdge()`)
- **Navigation:** `androidx.navigation:navigation-compose:2.10.2` (verified on Google Maven)
- **Lifecycle / Coroutines:** `androidx.lifecycle:lifecycle-runtime-compose:2.9.4`, `androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4`, `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` (cached locally)
## Persistence & Dependency Injection
- **Database:** `androidx.room:room-runtime:2.8.5`, `androidx.room:room-ktx:2.8.5`, `ksp("androidx.room:room-compiler:2.8.5")` (verified on Google Maven)
- **DI:** Manual `AppContainer` on `ADialerApplication` (zero Hilt/KSP overhead, explicit wiring, fast compilation).
## Android System Telephony & Scheduling APIs
- **Exact Scheduling:** `AlarmManager.setAlarmClock(AlarmClockInfo(triggerAtMs, showAppIntent), dispatchPendingIntent)` + paired external `+2s` `AlarmManager.setExactAndAllowWhileIdle` Watchdog `BroadcastReceiver`. Declares `Manifest.permission.SCHEDULE_EXACT_ALARM` ONLY (single clear permission model with live `canScheduleExactAlarms()` check & `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` recovery).
- **BAL Creator Opt-In:** `ActivityOptions.makeBasic()` using `setPendingIntentCreatorBackgroundActivityStartMode(MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)` on API 36+ / `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34–35 (verified in local `android-37.0\android.jar`).
- **Call Placement & Dual-SIM:** `TelecomManager.placeCall(uri, extras)` with `EXTRA_PHONE_ACCOUNT_HANDLE` resolved strictly via `PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION` + `TelephonyManager.getSubscriptionId(handle)` on API 30+ (guarded `SecurityException`) and `SubscriptionInfo` `subId`/`iccId` matching on API 26–29 — NEVER blind slot array indexing. Optional `EXTRA_START_CALL_WITH_SPEAKERPHONE` hint + guarded `AudioManager.setCommunicationDevice()` (API 31+) best-effort routing.
- **Call Completion Detection:** `TelephonyCallback.CallStateListener` (API 31+) / `PhoneStateListener` (API 26–30) with `sawOffhook` guard + `15s` `OFFHOOK` timeout watchdog + manifest `PHONE_STATE` fallback -> atomic Room `DIALING -> EVALUATING` lock -> parameterized `CallLog.Calls` polling (`DATE >= placedAtMillis - 1_500L`, `matchedCallLogId` deduplication, `PhoneNumberUtils.compare`).
- **Foreground Call Watcher:** `CallMonitorService` with `foregroundServiceType="specialUse"` (`FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` + mandatory `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" .../>`) started strictly from foreground `CallDispatchActivity` and `ServiceCompat.startForeground` gated for API 34+.
## Verification Stack
- **JVM Unit Tests:** `junit:4.13.2`, `kotlinx-coroutines-test`, fake `Clock` / `AlarmGateway` / `CallLogReader` / `EmergencyNumberChecker` (sub-second CI/local run).
- **Room / Android Instrumentation Tests:** `androidx.room:room-testing:2.8.5`, `androidx.test:core`, `androidx.test.ext:junit`, Android Lint (`lintDebug`).
<!-- GSD:stack-end -->

<!-- GSD:conventions-start source:CONVENTIONS.md -->

## Conventions

Conventions not yet established. Will populate as patterns emerge during development.
<!-- GSD:conventions-end -->

<!-- GSD:architecture-start source:ARCHITECTURE.md -->

## Architecture

Architecture not yet mapped. Follow existing patterns found in the codebase.
<!-- GSD:architecture-end -->

<!-- GSD:skills-start source:skills/ -->

## Project Skills

No project skills found. Add skills to any of: `.agents/skills/`, `.agents/skills/`, `.cursor/skills/`, `.github/skills/`, or `.codex/skills/` with a `SKILL.md` index file.
<!-- GSD:skills-end -->

<!-- GSD:workflow-start source:GSD defaults -->

## GSD Workflow Enforcement

Before using Edit, Write, or other file-changing tools, start work through a GSD command so planning artifacts and execution context stay in sync.

Use these entry points:
- `/gsd-fast` for a trivial task inline, with no subagents and no PLAN.md
- `/gsd-quick` for small fixes, doc updates, and ad-hoc tasks
- `/gsd-debug` for investigation and bug fixing
- `/gsd-execute-phase` for planned phase work

Do not make direct repo edits outside a GSD workflow unless the user explicitly asks to bypass it.
<!-- GSD:workflow-end -->

<!-- GSD:profile-start -->

## Developer Profile

> Profile not yet configured. Run `/gsd-profile-user` to generate your developer profile.
> This section is managed by `generate-claude-profile` -- do not edit manually.
<!-- GSD:profile-end -->
