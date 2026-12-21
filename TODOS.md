# TODOS — ADialer Backlog

### 1. [DIAL-01] Optional Default Phone / Dialer Role (`ROLE_DIALER` + `InCallService`)
- **What:** Allow optional opt-in to `RoleManager.ROLE_DIALER` implementing `InCallService` for exact real-time pickup detection (`Call.STATE_ACTIVE`) and configurable ring timeout hangup.
- **Why:** Post-call `CallLog` duration cannot distinguish a human answering from carrier voicemail greetings (`>0s`).
- **Pros:** Real-time pickup detection and guaranteed speakerphone routing.
- **Cons:** Replaces user's primary system phone app and requires building a full InCall dialer UI.
- **Context:** Carried forward from v1.0.0 backlog.
- **Effort estimate:** XL (human: ~2 weeks / CC: ~2 hours)
- **Priority:** P1
- **Depends on / blocked by:** v2.0 completion.

### 2. [SCHED-05] Calendar Day-of-Week Recurrence Rules
- **What:** Support weekly weekday masks (e.g., Mon/Wed/Fri at 09:00 AM) for both calls and SMS schedules.
- **Why:** Enables recurring weekly reminders without manually re-arming via Repeat.
- **Pros:** Expands utility beyond `N`-count cadence intervals.
- **Cons:** Adds multi-day recurrence picker UI and DST weekday scheduling rules.
- **Context:** Extends `IntervalPolicy` and `ScheduleEntity`.
- **Effort estimate:** M (human: ~2 days / CC: ~25 min)
- **Priority:** P2
- **Depends on / blocked by:** v2.0 Room schema stability.

### 3. [UI-04] Home Screen Jetpack Glance Widget
- **What:** Jetpack Glance home-screen widget showing the next scheduled call or SMS countdown with Pause/Resume and Repeat Last quick actions.
- **Why:** Zero-click home-screen status and panic-stop visibility.
- **Pros:** Instant visibility without opening ADialer.
- **Cons:** Glance Compose dependency and launcher widget refresh constraints.
- **Context:** Built atop `ScheduleDao` and `ScheduleEngine`.
- **Effort estimate:** M (human: ~1.5 days / CC: ~20 min)
- **Priority:** P2
- **Depends on / blocked by:** v2.0 `ScheduleEntity` (`taskType`) support.

## Future Updates (v2.1+)
- Send a task-complete notification when a scheduled Call or SMS sequence finishes.
- Redesign and update the app launcher icon.
- Add Buy Me a Coffee donation & credits options (Settings / About & README).
- Redesign Light Mode color palette (current light mode looks like a negative filter on the dark theme; keep Dark theme as-is and craft a dedicated light palette).
