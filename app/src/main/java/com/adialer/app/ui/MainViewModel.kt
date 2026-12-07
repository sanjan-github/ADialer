package com.adialer.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adialer.app.ADialerApplication
import com.adialer.app.data.AppSettings
import com.adialer.app.data.AttemptHistoryRow
import com.adialer.app.data.DiagnosticLogEntity
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.data.ScheduleWithAttempts
import com.adialer.app.data.ThemeMode
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.domain.OutcomeDisplayFormatter
import com.adialer.app.domain.PhoneValidationResult
import com.adialer.app.domain.PhoneValidator
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.scheduler.CreateScheduleRequest
import com.adialer.app.scheduler.SaveScheduleResult
import com.adialer.app.telephony.SimSlotInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class DashboardFilter(val label: String) {
    ALL("All"),
    IN_PROGRESS("In Progress"),
    WAITING("Waiting"),
    PAUSED("Paused"),
    ATTENTION_NEEDED("Attention Needed"),
    HISTORY("History")
}

data class ScheduleUiState(
    val schedules: List<ScheduleWithAttempts> = emptyList(),
    val lastSchedulableTask: ScheduleEntity? = null,
    val selectedFilter: DashboardFilter = DashboardFilter.ALL,
    val readiness: DeviceReadinessSnapshot? = null,
    val availableSims: List<SimSlotInfo> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ADialerApplication
    private val container = app.container

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings

    private val selectedFilterFlow = MutableStateFlow(DashboardFilter.ALL)
    private val readinessFlow = MutableStateFlow(ReadinessHelper.inspect(app))
    private val simsFlow = MutableStateFlow(container.callPlacer.getAvailableSims())
    private val snackbarFlow = MutableStateFlow<String?>(null)

    private val includeTestsFlow = settings
        .map { it.developerMode }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val allSchedulesFlow = includeTestsFlow.flatMapLatest { includeTests ->
        container.database.scheduleDao().observeAllWithAttempts(includeTests = includeTests)
    }

    val dashboardState: StateFlow<ScheduleUiState> = combine(
        combine(allSchedulesFlow, selectedFilterFlow, readinessFlow) { a, b, c -> Triple(a, b, c) },
        combine(simsFlow, settings, snackbarFlow) { a, b, c -> Triple(a, b, c) }
    ) { (allSchedules, filter, readiness), (sims, currentSettings, snackbar) ->
        val filtered = when (filter) {
            DashboardFilter.ALL -> allSchedules
            DashboardFilter.IN_PROGRESS -> allSchedules.filter { item ->
                item.schedule.status == ScheduleStatus.ACTIVE &&
                    item.attempts.any {
                        it.outcome == CallAttemptOutcome.DIALING ||
                            it.outcome == CallAttemptOutcome.SENDING ||
                            it.outcome == CallAttemptOutcome.EVALUATING
                    }
            }
            DashboardFilter.WAITING -> allSchedules.filter { item ->
                item.schedule.status == ScheduleStatus.ACTIVE &&
                    item.attempts.none {
                        it.outcome == CallAttemptOutcome.DIALING ||
                            it.outcome == CallAttemptOutcome.SENDING ||
                            it.outcome == CallAttemptOutcome.EVALUATING
                    }
            }
            DashboardFilter.PAUSED -> allSchedules.filter { it.schedule.status == ScheduleStatus.PAUSED }
            DashboardFilter.ATTENTION_NEEDED -> allSchedules.filter { it.schedule.status == ScheduleStatus.ATTENTION_NEEDED }
            DashboardFilter.HISTORY -> allSchedules.filter { it.schedule.status.isTerminal }
        }
        val lastTask = allSchedules
            .asSequence()
            .map { it.schedule }
            .filter { !it.isTest || currentSettings.developerMode }
            .maxByOrNull { it.createdAtMillis }

        ScheduleUiState(
            schedules = filtered,
            lastSchedulableTask = lastTask,
            selectedFilter = filter,
            readiness = readiness,
            availableSims = sims,
            settings = currentSettings,
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ScheduleUiState(
            readiness = readinessFlow.value,
            availableSims = simsFlow.value,
            settings = settings.value
        )
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val attemptHistory: StateFlow<List<AttemptHistoryRow>> = includeTestsFlow
        .flatMapLatest { includeTests ->
            container.database.callAttemptDao().observeHistoryRows(includeTests = includeTests)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> =
        container.database.diagnosticLogDao().observeRecent()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun setFilter(filter: DashboardFilter) {
        selectedFilterFlow.value = filter
    }

    fun refreshEnvironment() {
        readinessFlow.value = ReadinessHelper.inspect(app)
        simsFlow.value = container.callPlacer.getAvailableSims()
    }

    fun consumeSnackbar() {
        snackbarFlow.value = null
    }

    fun showMessage(message: String) {
        snackbarFlow.value = message
    }

    fun validatePhone(raw: String): PhoneValidationResult =
        PhoneValidator.validate(raw, container.emergencyNumberChecker)

    fun setThemeMode(mode: ThemeMode) = container.settingsRepository.setThemeMode(mode)
    fun setAmoledBlack(enabled: Boolean) = container.settingsRepository.setAmoledBlack(enabled)
    fun setDynamicColor(enabled: Boolean) = container.settingsRepository.setDynamicColor(enabled)
    fun setDefaultCancelShieldSeconds(seconds: Int) = container.settingsRepository.setDefaultCancelShieldSeconds(seconds)
    fun setDefaultChimeEnabled(enabled: Boolean) = container.settingsRepository.setDefaultChimeEnabled(enabled)
    fun setDefaultSpeakerphoneEnabled(enabled: Boolean) = container.settingsRepository.setDefaultSpeakerphoneEnabled(enabled)
    fun setDefaultStopIfAnswered(enabled: Boolean) = container.settingsRepository.setDefaultStopIfAnswered(enabled)
    fun setDefaultSimSubscriptionId(subscriptionId: Int?) = container.settingsRepository.setDefaultSimSubscriptionId(subscriptionId)
    fun setDefaultTotalRepeats(count: Int) = container.settingsRepository.setDefaultTotalRepeats(count)
    fun setDefaultInterval(value: Int, unit: IntervalUnit) = container.settingsRepository.setDefaultInterval(value, unit)

    fun addCustomSnippet(text: String) {
        if (container.settingsRepository.addCustomSnippet(text)) {
            snackbarFlow.value = "Saved message snippet"
        }
    }

    fun updateCustomSnippet(oldText: String, newText: String) {
        if (container.settingsRepository.updateCustomSnippet(oldText, newText)) {
            snackbarFlow.value = "Updated message snippet"
        }
    }

    fun removeCustomSnippet(text: String) {
        container.settingsRepository.removeCustomSnippet(text)
        snackbarFlow.value = "Removed snippet"
    }

    fun setDeveloperMode(enabled: Boolean) {
        container.settingsRepository.setDeveloperMode(enabled)
        if (!enabled) {
            viewModelScope.launch(Dispatchers.IO) {
                container.scheduleEngine.cancelActiveTestSchedules()
            }
            snackbarFlow.value = "Developer Mode disabled"
        }
    }

    suspend fun saveDraft(draft: ScheduleDraft): SaveScheduleResult {
        if (_isSaving.value) return SaveScheduleResult.Error("Save already in progress")
        val phoneResult = PhoneValidator.validate(draft.phoneRaw, container.emergencyNumberChecker)
        if (phoneResult is PhoneValidationResult.Invalid) {
            return SaveScheduleResult.Error(phoneResult.reason)
        }
        val validated = (phoneResult as PhoneValidationResult.Valid).phone
        val cleanBody = draft.messageBody.trim().takeIf { it.isNotEmpty() }
        if (draft.taskType == ScheduleType.SMS && cleanBody == null) {
            return SaveScheduleResult.Error("Enter a message to send")
        }
        val intervalMillis = draft.intervalValue.coerceAtLeast(1).toLong() * draft.intervalUnit.unitMillis
        val startAtMillis = if (draft.editingScheduleId == null && draft.quickOffsetMillis != null) {
            System.currentTimeMillis() + draft.quickOffsetMillis
        } else {
            draft.startAtMillis
        }
        val request = CreateScheduleRequest(
            contactName = draft.contactName,
            phoneRaw = validated.raw,
            phoneNormalized = validated.normalized,
            requestedStartAtMillis = startAtMillis,
            totalCalls = draft.totalCount,
            intervalMillis = intervalMillis,
            stopIfAnswered = if (draft.taskType == ScheduleType.SMS) false else draft.stopIfAnswered,
            simSlotIndex = draft.simSlotIndex,
            subscriptionId = draft.subscriptionId,
            chimeEnabled = if (draft.taskType == ScheduleType.SMS) false else draft.chimeEnabled,
            speakerphoneEnabled = if (draft.taskType == ScheduleType.SMS) false else draft.speakerphoneEnabled,
            cancelShieldSeconds = if (draft.taskType == ScheduleType.SMS) 0 else draft.cancelShieldSeconds,
            taskType = draft.taskType,
            messageBody = cleanBody,
            isTest = draft.isTest
        )

        _isSaving.value = true
        return try {
            val result = withContext(Dispatchers.IO) {
                if (draft.editingScheduleId == null) {
                    container.scheduleEngine.createSchedule(request)
                } else {
                    container.scheduleEngine.updateSchedule(draft.editingScheduleId, request)
                }
            }
            val verb = if (draft.taskType == ScheduleType.SMS) "SMS" else "call"
            when (result) {
                is SaveScheduleResult.Created -> {
                    snackbarFlow.value = if (result.needsExactAlarmGrant) {
                        "Saved, but grant Alarms & reminders in Readiness to fire"
                    } else {
                        "Scheduled $verb to ${validated.masked} (${draft.totalCount}x)"
                    }
                }
                SaveScheduleResult.Updated -> {
                    snackbarFlow.value = "Updated $verb schedule for ${validated.masked}"
                }
                is SaveScheduleResult.Error -> Unit
            }
            result
        } finally {
            _isSaving.value = false
        }
    }

    fun togglePauseResume(scheduleId: Long, currentlyActive: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (currentlyActive) {
                container.scheduleEngine.pauseSchedule(scheduleId)
                snackbarFlow.value = "Schedule paused"
            } else {
                val ok = container.scheduleEngine.resumeSchedule(scheduleId)
                snackbarFlow.value = if (ok) "Schedule resumed" else "Check Readiness permissions to resume"
            }
        }
    }

    fun skipNextAttempt(scheduleId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.scheduleEngine.skipAttempt(scheduleId)
            snackbarFlow.value = "Skipped next attempt"
        }
    }

    fun stopSequence(scheduleId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.scheduleEngine.stopSequence(scheduleId, "Stopped from Dashboard")
            snackbarFlow.value = "Schedule stopped"
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            container.scheduleEngine.deleteSchedule(scheduleId)
            snackbarFlow.value = "Removed schedule"
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.scheduleEngine.clearHistory()
            snackbarFlow.value = "Cleared completed history"
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.diagnosticLogDao().clearAll()
            snackbarFlow.value = "Diagnostic logs cleared"
        }
    }

    suspend fun buildMaskedDiagnosticsText(): String = withContext(Dispatchers.IO) {
        val logs = container.database.diagnosticLogDao().getRecentSnapshot(150)
        val attempts = attemptHistory.value.take(50)
        val readiness = ReadinessHelper.inspect(app)
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
        buildString {
            appendLine("=== ADialer Diagnostics (Masked) ===")
            appendLine("Device: ${readiness.manufacturerName} | SDK ${android.os.Build.VERSION.SDK_INT}")
            appendLine("Required Ready: ${readiness.requiredGrantedCount}/${readiness.requiredCount}")
            readiness.items.forEach {
                appendLine("  [${if (it.isGranted) "OK" else "MISSING"}] ${it.title}")
            }
            appendLine("--- Recent Attempts (${attempts.size}) ---")
            attempts.forEach { row ->
                val ts = fmt.format(Instant.ofEpochMilli(row.attempt.scheduledAtMillis))
                val masked = PhoneValidator.maskPhoneNumber(row.phoneNumberNormalized)
                val outcomeText = OutcomeDisplayFormatter.formatOutcomeLabel(row.attempt.outcome, row.taskType)
                val typeTag = if (row.taskType == ScheduleType.SMS) "SMS" else "Call"
                val bodyNote = if (row.taskType == ScheduleType.SMS) " | [message text redacted]" else ""
                val errText = row.attempt.errorDetail?.let { OutcomeDisplayFormatter.sanitizeDiagnosticText(it) } ?: ""
                appendLine("$ts | $typeTag | sch=${row.attempt.scheduleId} #${row.attempt.attemptNumber} | $masked | $outcomeText | dur=${row.attempt.durationSeconds ?: "-"}s$bodyNote | $errText")
            }
            appendLine("--- Traces (${logs.size}) ---")
            logs.forEach { log ->
                val ts = fmt.format(Instant.ofEpochMilli(log.timestampMillis))
                val cleanCat = OutcomeDisplayFormatter.formatCategoryLabel(log.category)
                val cleanMsg = OutcomeDisplayFormatter.sanitizeDiagnosticText(log.message)
                appendLine("$ts [$cleanCat] (sch=${log.scheduleId ?: "-"}) $cleanMsg")
            }
        }
    }

    suspend fun resolvePickedPhoneUri(context: Context, uri: Uri): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            try {
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        val num = if (numIdx >= 0) cursor.getString(numIdx) else null
                        return@withContext name to num
                    }
                }
            } catch (_: SecurityException) {
                return@withContext null to null
            }
            null to null
        }
}
