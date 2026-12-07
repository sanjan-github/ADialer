package com.adialer.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.data.ScheduleWithAttempts
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.OutcomeDisplayFormatter
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.ui.theme.adialerCardBorder
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchedulesScreen(
    uiState: ScheduleUiState,
    onSelectFilter: (DashboardFilter) -> Unit,
    onOpenReadiness: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewSchedule: (testIn10s: Boolean) -> Unit,
    onRepeatSchedule: (ScheduleEntity) -> Unit,
    onEditSchedule: (ScheduleWithAttempts) -> Unit,
    onTogglePauseResume: (Long, Boolean) -> Unit,
    onSkipNext: (Long) -> Unit,
    onStopSequence: (Long) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onSnackbarShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val hasActive = uiState.schedules.any { it.schedule.status == ScheduleStatus.ACTIVE }
    LaunchedEffect(hasActive) {
        while (hasActive) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onSnackbarShown()
        }
    }

    val readiness = uiState.readiness
    val devMode = uiState.settings.developerMode

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "ADialer",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (readiness != null) {
                        val ready = readiness.allRequiredReady
                        AssistChip(
                            onClick = onOpenReadiness,
                            label = {
                                Text(if (ready) "Ready" else "Fix (${readiness.requiredCount - readiness.requiredGrantedCount})")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (ready) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = "Device Readiness",
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (ready) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                labelColor = if (ready) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                leadingIconContentColor = if (ready) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        )
                    }
                    IconButton(onClick = onOpenLogs) {
                        Icon(Icons.Default.History, contentDescription = "Activity Logs")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        floatingActionButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (devMode) {
                    FilledTonalButton(
                        onClick = { onNewSchedule(true) },
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test 10s")
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = { onNewSchedule(false) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New Task") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DashboardFilter.entries) { filter ->
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }

            if (readiness != null && !readiness.allRequiredReady) {
                Card(
                    onClick = onOpenReadiness,
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Grant required calling & exact alarm permissions so tasks fire automatically when locked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (uiState.selectedFilter == DashboardFilter.HISTORY && uiState.schedules.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear History")
                    }
                }
            }

            val lastTask = uiState.lastSchedulableTask
            if (uiState.schedules.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (lastTask != null) {
                        RepeatLastBanner(
                            task = lastTask,
                            onRepeat = { onRepeatSchedule(lastTask) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    EmptyScheduleState(
                        filter = uiState.selectedFilter,
                        developerMode = devMode,
                        onScheduleNow = { onNewSchedule(false) },
                        onTestIn10s = { onNewSchedule(true) }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (lastTask != null) {
                        item(key = "repeat-last-banner") {
                            RepeatLastBanner(
                                task = lastTask,
                                onRepeat = { onRepeatSchedule(lastTask) }
                            )
                        }
                    }

                    items(uiState.schedules, key = { it.schedule.id }) { item ->
                        ScheduleCard(
                            item = item,
                            nowMillis = nowMillis,
                            onRepeat = { onRepeatSchedule(item.schedule) },
                            onEdit = { onEditSchedule(item) },
                            onTogglePauseResume = {
                                onTogglePauseResume(
                                    item.schedule.id,
                                    item.schedule.status == ScheduleStatus.ACTIVE
                                )
                            },
                            onSkipNext = { onSkipNext(item.schedule.id) },
                            onStopSequence = { onStopSequence(item.schedule.id) },
                            onDelete = { onDeleteSchedule(item.schedule.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepeatLastBanner(
    task: ScheduleEntity,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = task.contactName?.takeIf { it.isNotBlank() } ?: task.phoneNumberRaw
    val isSms = task.taskType == ScheduleType.SMS
    val kindWord = if (isSms) "Message" else "Call"
    val preview = if (isSms && !task.messageBody.isNullOrBlank()) " • \"${task.messageBody}\"" else ""

    Card(
        onClick = onRepeat,
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isSms) Icons.Default.Sms else Icons.Default.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Repeat Last: $label",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$kindWord • ${task.totalCalls}x • Every ${formatInterval(task.intervalMillis)}$preview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(onClick = onRepeat) {
                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Repeat")
            }
        }
    }
}

@Composable
private fun EmptyScheduleState(
    filter: DashboardFilter,
    developerMode: Boolean,
    onScheduleNow: () -> Unit,
    onTestIn10s: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            border = adialerCardBorder(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (filter == DashboardFilter.ALL) "No scheduled tasks yet" else "No ${filter.label.lowercase()} schedules",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pick a contact, choose Call or Message, set start time and cadence. ADialer handles every attempt offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onScheduleNow) {
                        Text("Schedule Task")
                    }
                    if (developerMode) {
                        OutlinedButton(onClick = onTestIn10s) {
                            Text("Test in 10s")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleCard(
    item: ScheduleWithAttempts,
    nowMillis: Long,
    onRepeat: () -> Unit,
    onEdit: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onSkipNext: () -> Unit,
    onStopSequence: () -> Unit,
    onDelete: () -> Unit
) {
    val sch = item.schedule
    val isSms = sch.taskType == ScheduleType.SMS
    val isSending = sch.status == ScheduleStatus.ACTIVE &&
        item.attempts.any { it.outcome == CallAttemptOutcome.SENDING }
    val isDialing = sch.status == ScheduleStatus.ACTIVE &&
        item.attempts.any {
            it.outcome == CallAttemptOutcome.DIALING ||
                it.outcome == CallAttemptOutcome.SENDING ||
                it.outcome == CallAttemptOutcome.EVALUATING
        }

    val displayName = sch.contactName?.takeIf { it.isNotBlank() } ?: sch.phoneNumberRaw
    val initials = displayName
        .trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "#" }

    val (badgeText, badgeContainer, badgeContent) = when {
        isSending -> Triple(
            "Sending",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        isDialing -> Triple(
            "Dialing",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        sch.status == ScheduleStatus.ACTIVE -> Triple(
            "Waiting",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        sch.status == ScheduleStatus.PAUSED -> Triple(
            "Paused",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        sch.status == ScheduleStatus.ATTENTION_NEEDED -> Triple(
            "Attention Needed",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        sch.status == ScheduleStatus.COMPLETED_ANSWERED -> Triple(
            "Answered",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        sch.status == ScheduleStatus.COMPLETED_ALL -> Triple(
            if (isSms) "All Sent" else "Completed",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurface
        )
        else -> Triple(
            "Cancelled",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Card(
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSms) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSms) {
                        Icon(
                            Icons.Default.Sms,
                            contentDescription = "Scheduled Message",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (sch.isTest) {
                            Box(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Test",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                    Text(
                        text = sch.phoneNumberRaw,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!sch.status.isTerminal) {
                    Switch(
                        checked = sch.status == ScheduleStatus.ACTIVE,
                        enabled = !isDialing,
                        onCheckedChange = { onTogglePauseResume() }
                    )
                }
            }

            if (isSms && !sch.messageBody.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = sch.messageBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(badgeContainer)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeContent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val simText = sch.simSlotIndex?.let { "SIM ${it + 1}" } ?: "Default SIM"
                val unitNoun = if (isSms) "msgs" else "calls"
                Text(
                    text = "$simText • ${sch.completedCalls}/${sch.totalCalls} $unitNoun • Every ${formatInterval(sch.intervalMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isSms) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sch.stopIfAnswered) "Stop if answered" else "Always call ${sch.totalCalls}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (sch.chimeEnabled) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Pre-call chime enabled",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (sch.speakerphoneEnabled) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Speakerphone hint enabled",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (sch.status == ScheduleStatus.ACTIVE && sch.nextTriggerAtMillis != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val nextAttempt = (sch.completedCalls + 1).coerceAtMost(sch.totalCalls)
                val remainingMs = (sch.nextTriggerAtMillis - nowMillis).coerceAtLeast(0L)
                val formattedWhen = formatEpoch(sch.nextTriggerAtMillis)
                val attemptWord = if (isSms) "Message" else "Attempt"
                Text(
                    text = "$attemptWord $nextAttempt/${sch.totalCalls} in ${formatCountdown(remainingMs)} ($formattedWhen)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val err = sch.lastError
            if (!err.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = OutcomeDisplayFormatter.sanitizeDiagnosticText(err),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRepeat) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Repeat")
                }

                if (sch.status == ScheduleStatus.ACTIVE && !isDialing) {
                    TextButton(onClick = onSkipNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Skip")
                    }
                    TextButton(onClick = onStopSequence) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }
                } else if (sch.status == ScheduleStatus.PAUSED || sch.status == ScheduleStatus.ATTENTION_NEEDED) {
                    TextButton(onClick = onTogglePauseResume) {
                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }

                if (!sch.status.isTerminal && !isDialing) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit schedule")
                    }
                }

                IconButton(onClick = onDelete, enabled = !isDialing) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = if (sch.status.isTerminal) "Delete schedule" else "Stop and archive"
                    )
                }
            }
        }
    }
}

private fun formatCountdown(millis: Long): String {
    val totalSec = millis / 1_000L
    val hours = totalSec / 3_600L
    val mins = (totalSec % 3_600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0 -> "${hours}h ${mins}m ${secs}s"
        mins > 0 -> String.format(Locale.US, "%02d:%02d", mins, secs)
        else -> "${secs}s"
    }
}

private fun formatInterval(millis: Long): String = when {
    millis % 86_400_000L == 0L -> "${millis / 86_400_000L}d"
    millis % 3_600_000L == 0L -> "${millis / 3_600_000L}h"
    millis % 60_000L == 0L -> "${millis / 60_000L}m"
    else -> "${millis / 1_000L}s"
}

private val DATE_TIME_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, h:mm a").withZone(ZoneId.systemDefault())

private fun formatEpoch(millis: Long): String = DATE_TIME_FMT.format(Instant.ofEpochMilli(millis))
