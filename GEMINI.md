<!-- GSD:project-start source:PROJECT.md -->

## Project

**ADialer v2.0**

ADialer is an offline-first native Android call and SMS scheduling application built with Kotlin, Jetpack Compose, and Material 3. Users schedule single or recurring carrier phone calls and SMS messages for any contact or phone number, choosing start date/time, repeat count (`N`), cadence (`Δt`), and SIM slot (`SIM 1` / `SIM 2` / `System Default`), with reliable lockscreen/background execution, theme personalization (`System`, `Light`, `Dark`, and pure `#000000` `AMOLED`), 1-tap task repeating, and clean consumer-grade Activity Logs.

**Core Value:** Every scheduled call or SMS must fire deterministically on time — even across Doze mode, screen lock, dual-SIM configurations, and device reboots — with zero cloud dependency and zero leaked PII.

### Constraints

- **Offline & Privacy:** Zero `INTERNET` permission, `allowBackup="false"`, mask phone numbers AND redact SMS message bodies in any exported diagnostic text.
- **Android 13–17 Sideload Restrictions:** `SEND_SMS` is hard-restricted on sideloaded APKs; must handle runtime denial/restricted settings gracefully without crashes and guide users via `ReadinessScreen`.
- **Non-Destructive Upgrade:** Room `Migration(1, 2)` must preserve all existing v1.0 schedules, attempts, and logs cleanly.
- **UI Craft (`impeccable` Operate mode):** Familiar Material 3 controls, crisp AMOLED contrast, `adjustResize` + `imePadding` / `WindowInsetsRulers`, zero startup theme flash.

<!-- GSD:project-end -->

<!-- GSD:stack-start source:research/STACK.md -->

## Technology Stack

- **Existing Core (Retain):** Kotlin `2.2.10`, AGP `9.4.1`, Compose BOM `2026.02.01`, Material 3 `1.4.0`, Navigation Compose `2.10.2`, Room `2.8.5` (KSP `2.3.15`), JUnit `4.13.2`, `kotlinx-coroutines-test`, AndroidX Test Runner `1.6.2`.
- **No Unnecessary Dependencies Added:**
- **Manifest & Window Flags:**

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
