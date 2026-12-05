# TODOS — ADialer Backlog (Deferred from v1.0)

### 1. [DIAL-01 / V2-1] Default Phone / Dialer Role (`ROLE_DIALER` + `InCallService`)
- **What:** Allow optional opt-in to `RoleManager.ROLE_DIALER` implementing `InCallService` to read exact `Call.STATE_DIALING` vs `Call.STATE_ACTIVE` transitions and auto-disconnect unanswered rings after `X` seconds.
- **Why:** Post-call `CallLog.Calls.DURATION` cannot distinguish a human answering from a carrier voicemail greeting (>0s), and cannot force-enable speakerphone reliably on OEMs restricting non-dialers; `InCallService` provides real-time pickup accuracy, audio control, and auto-hangup.
- **Pros:** True real-time answered detection, configurable ring timeout before redial, guaranteed speakerphone control.
- **Cons:** Requires replacing user's default system phone app and building a full custom In-Call screen (dialpad, hold, swap, Bluetooth routing).
- **Context:** See `.planning/research/FEATURES.md` and `MASTER-PLAN.md` Decision `D2`.
- **Effort estimate:** XL (human: ~2 weeks / CC: ~2 hours)
- **Priority:** P1
- **Depends on / blocked by:** Validated v1.0 APK testing on physical phone.

### 2. [SCHED-05 / V2-2] Calendar Day-of-Week Recurrence Rules
- **What:** Support weekly weekday masks (e.g., Mon/Wed/Fri at 09:00 AM) in addition to start Date/Time + `N` count + interval.
- **Why:** Useful for recurring weekly check-ins without manually recreating schedules.
- **Pros:** Expands utility from burst/interval dialing to routine weekly call habits.
- **Cons:** Adds multi-day recurrence UI and DST weekday scheduling complexity.
- **Effort estimate:** M (human: ~2 days / CC: ~25 min)
- **Priority:** P2
- **Depends on / blocked by:** v1.0 Phase 1 `IntervalPolicy` & Phase 4 `ScheduleEditorSheet`.

### 3. [UI-04 / V2-3] Home Screen Glance Widget
- **What:** Jetpack Glance home-screen widget displaying the next scheduled call countdown with a quick Pause/Resume button (inspired by `autoredial-ce`'s `WidgetStatus`).
- **Why:** At-a-glance status and panic-stop directly from the launcher home screen.
- **Pros:** Zero-click visibility of upcoming calls.
- **Cons:** Widget battery updates and Glance Compose dependency overhead.
- **Effort estimate:** M (human: ~1.5 days / CC: ~20 min)
- **Priority:** P2
- **Depends on / blocked by:** v1.0 Room schedule repository.

### 4. [DATA-01 / V2-4] Bulk Schedule Templates & JSON/CSV Export
- **What:** Save reusable presets (contact + count + interval) and import/export schedules as local JSON/CSV files.
- **Why:** Power users calling multiple clinics/lines repeatedly can clone schedules in one tap.
- **Pros:** Faster repeat creation and easy device-to-device backup.
- **Cons:** File picker SAF permissions and schema validation overhead.
- **Effort estimate:** S (human: ~1 day / CC: ~15 min)
- **Priority:** P3
- **Depends on / blocked by:** v1.0 database schema stability.
