# ADialer — Google Play Store Compliance & Reviewer Guide

**App Name:** ADialer (`com.adialer.app`)  
**Version:** `2.0.0` (`versionCode = 2`)  
**Architecture:** 100% Offline-First Native Android (Kotlin, Jetpack Compose, Room)  
**Target / Compile SDK:** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`

---

## 1. App Overview & Why We Use ADialer

**ADialer** is a personal productivity and communication-scheduling utility for Android. It lets users schedule **user-initiated, time-based carrier phone calls and SMS messages** to a chosen contact or phone number—either once or on a recurring cadence—when they cannot manually dial or text at that exact moment (for example: medication/check-in reminders, follow-up calls, or recurring wake-up/reachability attempts).

### Why Users Need ADialer
- **Hands-Free & Scheduled Follow-Ups:** Schedule a call or SMS for a specific future date and time, or use quick offsets (`+1m`, `+5m`, `+15m`, `+1h`), with configurable repeat count (`N`) and interval (`Δt`).
- **Dual-SIM Control:** Explicitly route scheduled calls or messages through `SIM 1`, `SIM 2`, or `System Default`.
- **Accidental-Call Prevention:** A configurable **Cancel Shield** (`0s` Instant, `3s`, or `5s`) with pre-call chime/vibration wakes the screen before placing a scheduled call so the user can **Call Now**, **Skip**, or **Stop** before dialing.
- **100% Private & Offline:** ADialer has **no `INTERNET` permission**, no cloud backend, no user accounts, and no analytics. All schedules and logs stay strictly on the user's device.

---

## 2. Core Functionality & User-Initiated Flows

1. **Schedule Creation (`ScheduleEditorSheet`):**
   - The user chooses **Call** or **Message**, picks a contact or enters a phone number (emergency numbers are blocked), sets start time, repeat count, interval, and SIM slot.
   - For **Messages**, the user composes text (with live GSM-7/Unicode segment counting and optional local snippets).
2. **Exact Scheduling (`AlarmScheduler` + `ScheduleEngine`):**
   - Uses `AlarmManager.setAlarmClock()` + `DispatchWatchdogReceiver` (`+2s` fallback) so user-scheduled tasks fire reliably at the requested time, even in Doze mode.
3. **Execution & User Controls:**
   - **Calls:** Opens `CallDispatchActivity` (lockscreen-capable Cancel Shield) -> places call via `TelecomManager` (`CallPlacer`) -> monitors completion via `CallMonitorService` (`specialUse` foreground service) and `CallLogHelper` (only if user enables *"Stop if answered"*).
   - **Messages:** Dispatches silently in background via `SmsDispatchReceiver` + `SmsManager` (`AndroidSmsSender`) and tracks carrier `SMS_SENT` / `SMS_DELIVERED` receipts (`SmsReceiptReceiver` + `SmsDispatchCoordinator`).
   - **Live Shade Controls:** Persistent countdown notification offers **Call Now / Send Now**, **Skip Next**, and **Stop**.
4. **1-Tap Repeat & Clean Activity Logs:**
   - Users can repeat their last task or any past task in one tap, and inspect human-readable **Activity Logs** (with `Developer Mode` off by default).

---

## 3. Google Play Permission & Policy Justifications

Every permission in `app/src/main/AndroidManifest.xml` is tied directly to user-facing scheduling functionality. ADialer never accesses data in the background for advertising, analytics, or off-device transmission.

### A. Strictly Regulated Permissions (Play Console Declarations Required)

| Permission / FGS Type | Play Policy Category | Why ADialer Needs It & Why Alternatives Don't Work | Fallback If Denied |
|---|---|---|---|
| `SEND_SMS` | **SMS & Call Log Policy** | Required to dispatch **user-scheduled** carrier SMS messages automatically at the scheduled time without waking the screen or forcing manual confirmation (`SmsManager`). Standard `Intent.ACTION_SENDTO` opens the messaging app and waits for a manual tap, which breaks unattended scheduled delivery. | Optional (`isRequired = false` in `ReadinessHelper`). Call scheduling works normally; SMS mode prompts the user to grant `SEND_SMS`. |
| `READ_CALL_LOG` | **SMS & Call Log Policy** | Used **only** for the optional *"Stop early if answered"* feature: after a scheduled call finishes, `CallLogHelper` checks `CallLog.Calls.DURATION > 0` for that specific scheduled number/timestamp to stop remaining repeats once the recipient answers. | Optional (`isRequired = false`). Calls still place on schedule; remaining repeats simply run for the full count `N`. |
| `SCHEDULE_EXACT_ALARM` | **Exact Alarm Policy** | Core utility is **time-exact** scheduled calling and messaging. Inexact alarms (`set()` / `setWindow()`) can be deferred by Android Doze by minutes or hours, breaking exact-time schedules. | Schedule is marked `ATTENTION_NEEDED` and user is guided to Device Readiness (`ACTION_REQUEST_SCHEDULE_EXACT_ALARM`). |
| `USE_FULL_SCREEN_INTENT` | **Full-Screen Intent Policy** | Required on Android 14+ so the **Cancel Shield** (`CallDispatchActivity`) can appear over the lockscreen before a scheduled call dials, giving the user `3s`–`5s` to cancel or skip. | Optional (`isRequired = false`). Falls back to high-priority notification without breaking call scheduling. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | **Foreground Service (`specialUse`) Policy** | `CallMonitorService` runs briefly during an active scheduled call (`15s` `OFFHOOK` watchdog) to detect when the call ends and schedule the next recurring attempt accurately. Standard FGS types (`phoneCall`) require `ConnectionService` / `ROLE_DIALER`, which ADialer does not hold. | Falls back to `PhoneStateFallbackReceiver` + `+20s` `DispatchWatchdogReceiver` timeout. |

> **Important Play Store Review Note on `SEND_SMS` & `READ_CALL_LOG`:**  
> Google Play's SMS and Call Log policy restricts `SEND_SMS` and `READ_CALL_LOG` primarily to Default Handlers or narrow approved exceptions. If Play Review rejects `SEND_SMS` or `READ_CALL_LOG` for non-default-handler scheduling, keep `SEND_SMS` / `READ_CALL_LOG` only in the **GitHub / sideload APK** flavor and publish a **Play Store flavor** that omits them (using `ACTION_DIAL` / `ACTION_SENDTO` or Call-only without CallLog polling).

### B. Standard & Optional Runtime Permissions

| Permission | Purpose |
|---|---|
| `CALL_PHONE` | Required to place scheduled cellular calls via `TelecomManager.placeCall()`. |
| `READ_PHONE_STATE` | Detects active/busy lines (to defer collisions safely) and enumerates active SIMs for Dual-SIM selection. |
| `POST_NOTIFICATIONS` | Displays ongoing countdown notifications (`Send Now` / `Call Now` / `Skip` / `Stop`), monitor FGS status, and permission alerts. |
| `RECEIVE_BOOT_COMPLETED` | Re-hydrates and re-arms active schedules after device reboot or app update (`BootAndPackageReceiver`). |
| `MODIFY_AUDIO_SETTINGS`, `VIBRATE` | Plays optional pre-call alert chime/vibration and best-effort speakerphone routing. |
| `READ_CONTACTS` | Optional; used **only** when the user taps **Pick** to select a phone number from their address book. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW` | Optional safeguards on OEM devices (Samsung, Xiaomi, Oppo, Realme) to prevent background task killing. |

---

## 4. Google Play Data Safety & Privacy Declaration

ADialer qualifies for the strongest **Data Safety** posture on Google Play:

- **Does your app collect or share any of the required user data types?** -> **No.**
- **Is all user data collected by your app encrypted in transit?** -> **Not applicable** (zero network transmission; `INTERNET` permission is not declared).
- **Do you provide a way for users to request that their data is deleted?** -> **All data is local** (`allowBackup="false"`); users can delete individual schedules, clear history, or uninstall the app to erase all data immediately.
- **On-Device Privacy Hygiene:** Phone numbers are masked (`+15•••••5678`) and SMS message bodies are redacted in exported diagnostic text and lockscreen notifications.

---

## 5. Play Console Reviewer Instructions (Copy-Paste Ready)

Use the following text in **Play Console -> App content -> App access / Permissions declaration**:

> **App Access:** ADialer is 100% offline and requires no login or account credentials.  
> **How to Test Core Functionality:**  
> 1. Open ADialer and tap **Ready / Fix** in the top bar to grant required permissions (`Phone`, `Phone State`, `Alarms & reminders`, `Notifications`, and optionally `Send SMS`).  
> 2. Tap **New Task**, choose **Call** or **Message**, enter a test number, pick `+1m`, and tap **Schedule**.  
> 3. Observe the live countdown card and persistent notification shade controls (**Skip**, **Stop**).  
> 4. Open **Settings** (gear icon) to test **Light / Dark / Pure Black AMOLED** themes and task defaults.

*(Before submitting `specialUse` FGS or `SEND_SMS` / `READ_CALL_LOG` declarations in Play Console, record a short 30–60 second screen capture showing steps 1–3 above and paste its unlisted YouTube URL into the declaration form.)*
