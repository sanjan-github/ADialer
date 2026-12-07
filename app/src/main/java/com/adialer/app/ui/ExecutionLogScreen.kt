package com.adialer.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adialer.app.data.AttemptHistoryRow
import com.adialer.app.data.DiagnosticLogEntity
import com.adialer.app.domain.OutcomeDisplayFormatter
import com.adialer.app.domain.PhoneValidator
import com.adialer.app.domain.ScheduleType
import com.adialer.app.ui.theme.adialerCardBorder
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val LOG_TIME_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d HH:mm:ss").withZone(ZoneId.systemDefault())

private enum class ActivityTypeFilter(val label: String) {
    ALL("All"),
    CALLS("Calls"),
    MESSAGES("Messages")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExecutionLogScreen(
    attempts: List<AttemptHistoryRow>,
    traces: List<DiagnosticLogEntity>,
    developerMode: Boolean = false,
    onCopyDiagnostics: suspend () -> String,
    onClearLogs: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember(developerMode) { mutableIntStateOf(0) }
    var typeFilter by remember { mutableStateOf(ActivityTypeFilter.ALL) }

    val filteredAttempts = remember(attempts, typeFilter) {
        when (typeFilter) {
            ActivityTypeFilter.ALL -> attempts
            ActivityTypeFilter.CALLS -> attempts.filter { it.taskType == ScheduleType.CALL }
            ActivityTypeFilter.MESSAGES -> attempts.filter { it.taskType == ScheduleType.SMS }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Activity Logs") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (developerMode) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val text = onCopyDiagnostics()
                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("ADialer Diagnostics", text)
                                    )
                                    snackbarHostState.showSnackbar("Masked diagnostics copied to clipboard")
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Diagnostics")
                        }
                        IconButton(onClick = onClearLogs) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Diagnostic Traces")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (developerMode) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Activity (${attempts.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Diagnostic Traces (${traces.size})") }
                    )
                }
            }

            if (!developerMode || selectedTab == 0) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ActivityTypeFilter.entries) { filter ->
                        FilterChip(
                            selected = typeFilter == filter,
                            onClick = { typeFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }

                if (filteredAttempts.isEmpty()) {
                    EmptyLogPlaceholder(
                        when (typeFilter) {
                            ActivityTypeFilter.ALL -> "No scheduled call or message activity yet."
                            ActivityTypeFilter.CALLS -> "No scheduled call attempts yet."
                            ActivityTypeFilter.MESSAGES -> "No scheduled message activity yet."
                        }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredAttempts, key = { it.attempt.id }) { row ->
                            AttemptRowCard(row)
                        }
                    }
                }
            } else {
                if (traces.isEmpty()) {
                    EmptyLogPlaceholder("No diagnostic traces yet.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(traces, key = { it.id }) { trace ->
                            DiagnosticTraceCard(trace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLogPlaceholder(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AttemptRowCard(row: AttemptHistoryRow) {
    val att = row.attempt
    val isSms = row.taskType == ScheduleType.SMS
    val label = row.contactName?.takeIf { it.isNotBlank() }
        ?: PhoneValidator.maskPhoneNumber(row.phoneNumberNormalized)
    val whenText = LOG_TIME_FMT.format(Instant.ofEpochMilli(att.scheduledAtMillis))
    val outcomeLabel = OutcomeDisplayFormatter.formatOutcomeLabel(att.outcome, row.taskType)

    val subtitleText = if (isSms) {
        val partsCount = att.smsPartCount.coerceAtLeast(1)
        val partWord = if (partsCount == 1) "part" else "parts"
        "Scheduled: $whenText  •  $partsCount $partWord"
    } else {
        val durText = att.durationSeconds?.let { "${it}s" } ?: "-"
        "Scheduled: $whenText  •  Duration: $durText"
    }

    Card(
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isSms) Icons.Default.Sms else Icons.Default.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$label  •  ${if (isSms) "Message" else "Attempt"} #${att.attemptNumber}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = outcomeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val err = att.errorDetail
            if (!err.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = OutcomeDisplayFormatter.sanitizeDiagnosticText(err),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun DiagnosticTraceCard(trace: DiagnosticLogEntity) {
    val ts = LOG_TIME_FMT.format(Instant.ofEpochMilli(trace.timestampMillis))
    val cleanCategory = OutcomeDisplayFormatter.formatCategoryLabel(trace.category)
    val cleanMessage = OutcomeDisplayFormatter.sanitizeDiagnosticText(trace.message)
    Card(
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "[$cleanCategory]" + (trace.scheduleId?.let { " Schedule #$it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = ts,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = cleanMessage,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
