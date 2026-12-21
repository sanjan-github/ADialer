# Features Research: ADialer v2.0

## Landscape Patterns Studied
- **Theme & Settings (`JunkFood02/Seal`, `T8RIN/ImageToolbox`, `zhanghai/ComposePreference`)**: 3-way theme mode (`System` / `Light` / `Dark`), independent `Pure Black (AMOLED)` switch disabled when forced to Light, `Dynamic Color` toggle on API 31+, stepped tonal dark containers (`#000000` canvas with `#0D0D0D` / `#141414` / `#1D1D1D` / `#262626` surfaces and `outlineVariant = #2C2C2E` borders), and grouped preference cards.
- **Scheduled SMS (`FossifyOrg/Messages`, `octoshrimpy/quik`)**: Offline Dual-SIM `SmsManager` scheduling via exact alarms, GSM-7 (160/153 chars) vs UCS-2 (70/67 chars) segment calculator, quick message snippets, and delivery/sent receipt feedback.
- **Operate UI Craft (`impeccable`)**: Unified `Call | Message` composer toggle avoids redundant pickers; quick-start offset pills (`+1m`, `+5m`, `+15m`, `+1h`) make repeating tasks effortless; clean Activity Logs omit internal debug traces unless Developer Mode is enabled.
