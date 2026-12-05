package com.adialer.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adialer.app.ADialerApplication
import com.adialer.app.data.AttemptHistoryRow
import com.adialer.app.data.DiagnosticLogEntity
import com.adialer.app.data.ScheduleWithAttempts
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.PhoneValidationResult
import com.adialer.app.domain.PhoneValidator
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.scheduler.CreateScheduleRequest
import com.adialer.app.scheduler.SaveScheduleResult
import com.adialer.app.telephony.SimSlotInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class DashboardFilter(val label: String) {
    ALL("All"),
    DIALING("Dialing"),
    WAITING("Waiting"),
    PAUSED("Paused"),
    ATTENTION_NEEDED("Attention Needed"),
    HISTORY("History")
}

data class ScheduleUiState(
    val schedules: List<ScheduleWithAttempts> = emptyList(),
    val selectedFilter: DashboardFilter = DashboardFilter.ALL,
    val readiness: DeviceReadinessSnapshot? = null,
    val availableSims: List<SimSlotInfo> = emptyList(),
    val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ADialerApplication
    private val container = app.container

    private val selectedFilterFlow = MutableStateFlow(DashboardFilter.ALL)
    private val readinessFlow = MutableStateFlow(ReadinessHelper.inspect(app))
    private val simsFlow = MutableStateFlow(container.callPlacer.getAvailableSims())
    private val snackbarFlow = MutableStateFlow<String?>(null)

    val dashboardState: StateFlow<ScheduleUiState> = combine(
        container.database.scheduleDao().observeAllWithAttempts(),
        selectedFilterFlow,
        readinessFlow,
        simsFlow,
        snackbarFlow
    ) { allSchedules, filter, readiness, sims, snackbar ->
        val filtered = when (filter) {
            DashboardFilter.ALL -> allSchedules
            DashboardFilter.DIALING -> allSchedules.filter { item ->
                item.schedule.status == ScheduleStatus.ACTIVE &&
                    item.attempts.any { it.outcome == CallAttemptOutcome.DIALING || it.outcome == CallAttemptOutcome.EVALUATING }
            }
            DashboardFilter.WAITING -> allSchedules.filter { item ->
                item.schedule.status == ScheduleStatus.ACTIVE &&
                    item.attempts.none { it.outcome == CallAttemptOutcome.DIALING || it.outcome == CallAttemptOutcome.EVALUATING }
            }
            DashboardFilter.PAUSED -> allSchedules.filter { it.schedule.status == ScheduleStatus.PAUSED }
            DashboardFilter.ATTENTION_NEEDED -> allSchedules.filter { it.schedule.status == ScheduleStatus.ATTENTION_NEEDED }
            DashboardFilter.HISTORY -> allSchedules.filter { it.schedule.status.isTerminal }
        }
        ScheduleUiState(
            schedules = filtered,
            selectedFilter = filter,
            readiness = readiness,
            availableSims = sims,
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ScheduleUiState(
            readiness = readinessFlow.value,
            availableSims = simsFlow.value
        )
    )

    val attemptHistory: StateFlow<List<AttemptHistoryRow>> =
        container.database.callAttemptDao().observeHistoryRows()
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

    suspend fun saveSchedule(
        editingScheduleId: Long?,
        contactName: String?,
        phoneRaw: String,
        requestedStartAtMillis: Long,
        totalCalls: Int,
        intervalMillis: Long,
        stopIfAnswered: Boolean,
        simSlotIndex: Int?,
        subscriptionId: Int?,
        chimeEnabled: Boolean,
        speakerphoneEnabled: Boolean,
        cancelShieldSeconds: Int
    ): SaveScheduleResult {
        if (_isSaving.value) return SaveScheduleResult.Error("Save already in progress")
        val phoneResult = PhoneValidator.validate(phoneRaw, container.emergencyNumberChecker)
        if (phoneResult is PhoneValidationResult.Invalid) {
            return SaveScheduleResult.Error(phoneResult.reason)
        }
        val validated = (phoneResult as PhoneValidationResult.Valid).phone
        val request = CreateScheduleRequest(
            contactName = contactName,
            phoneRaw = validated.raw,
            phoneNormalized = validated.normalized,
            requestedStartAtMillis = requestedStartAtMillis,
            totalCalls = totalCalls,
            intervalMillis = intervalMillis,
            stopIfAnswered = stopIfAnswered,
            simSlotIndex = simSlotIndex,
            subscriptionId = subscriptionId,
            chimeEnabled = chimeEnabled,
            speakerphoneEnabled = speakerphoneEnabled,
            cancelShieldSeconds = cancelShieldSeconds
        )

        _isSaving.value = true
        return try {
            val result = withContext(Dispatchers.IO) {
                if (editingScheduleId == null) {
                    container.scheduleEngine.createSchedule(request)
                } else {
                    container.scheduleEngine.updateSchedule(editingScheduleId, request)
                }
            }
            when (result) {
                is SaveScheduleResult.Created -> {
                    snackbarFlow.value = if (result.needsExactAlarmGrant) {
                        "Saved, but grant Alarms & reminders in Readiness to fire"
                    } else {
                        "Scheduled ${validated.masked} (${totalCalls}x)"
                    }
                }
                SaveScheduleResult.Updated -> {
                    snackbarFlow.value = "Updated schedule for ${validated.masked}"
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
                appendLine("$ts | sch=${row.attempt.scheduleId} #${row.attempt.attemptNumber} | $masked | ${row.attempt.outcome} | dur=${row.attempt.durationSeconds ?: "-"}s | ${row.attempt.errorDetail ?: ""}")
            }
            appendLine("--- Traces (${logs.size}) ---")
            logs.forEach { log ->
                val ts = fmt.format(Instant.ofEpochMilli(log.timestampMillis))
                appendLine("$ts [${log.category}] (sch=${log.scheduleId ?: "-"}) ${log.message}")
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
