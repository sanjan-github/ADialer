# Architecture Research: ADialer v2.0

- **Single Unified Engine (`ScheduleEngine`)**: `ScheduleEntity` carries `taskType` (`CALL` | `SMS`), `messageBody`, and `isTest`. Both Calls and SMS reuse `ScheduleStateMachine`, `IntervalPolicy`, `BootAndPackageReceiver`, countdown notifications, `Skip Next`, and `Stop`.
- **Channel Split at Dispatch**:
  - `CALL` -> `AlarmScheduler.scheduleDispatch` -> `CallDispatchActivity` (3s Cancel Shield) -> `CallPlacer` -> `CallMonitorService` -> `CallLogHelper` -> `ScheduleEngine.finishEvaluationAndAdvance`.
  - `SMS` -> `AlarmScheduler.scheduleSmsDispatch` -> `SmsDispatchReceiver` (`goAsync()`) -> `SmsSender.sendMultipart` -> `SmsReceiptReceiver` (`SMS_SENT` advances schedule & arms next recurring SMS; `SMS_DELIVERED` upgrades `SMS_SENT -> SMS_DELIVERED` in place without double-counting) + `+30s` `DispatchWatchdogReceiver` timeout safeguard.
- **Theme & Settings Flow**: `AppSettingsRepository` (`StateFlow<AppSettings>`) in `AppContainer` feeds `ADialerTheme` in `MainActivity` and `CallDispatchActivity`, `MainViewModel`, `ScheduleEditorSheet` defaults, `SchedulesScreen`, and `ExecutionLogScreen`.
