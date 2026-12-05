# Security Policy

## Supported Versions

| Version | Supported |
| ------- | --------- |
| `1.0.x` | Yes       |

## Security & Privacy Guarantees

ADialer is designed as an **offline-first** personal utility:

- **No network access:** No `INTERNET` permission, no telemetry, no analytics, and no third-party cloud SDKs.
- **No cloud backups:** `android:allowBackup="false"` prevents scheduled numbers and call attempt logs from syncing externally.
- **Safety guards:** Emergency numbers (`PhoneNumberUtils.isEmergencyNumber`) are rejected prior to scheduling or dialing, and diagnostic exports in **Execution Logs -> Copy Diagnostics** mask phone numbers automatically.
- **Trampoline-free & scoped IPC:** Internal `PendingIntent`s target explicit package-scoped components, alarms use `PendingIntent.FLAG_IMMUTABLE`, and unexported receivers protect internal state transitions.

## Reporting a Vulnerability

Please do **not** open a public GitHub issue for security vulnerabilities.

Instead, report security issues privately using GitHub Security Advisories:

- <https://github.com/sanjan-github/ADialer/security/advisories/new>

Include your Android version, device model/OEM, reproduction steps, and any masked diagnostic context. Reports are reviewed on a best-effort basis with updates provided once reproduced or patched.
