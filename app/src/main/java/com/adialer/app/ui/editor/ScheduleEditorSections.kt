package com.adialer.app.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adialer.app.data.PresetSnippets
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.domain.ScheduleType
import com.adialer.app.domain.SmsSegmentCalculator
import com.adialer.app.telephony.SimSlotInfo
import com.adialer.app.ui.theme.adialerCardBorder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class IntervalPreset(val label: String, val value: Int, val unit: IntervalUnit)
private data class StartQuickOffset(val label: String, val offsetMillis: Long)

private val INTERVAL_PRESETS = listOf(
    IntervalPreset("10s", 10, IntervalUnit.SECONDS),
    IntervalPreset("30s", 30, IntervalUnit.SECONDS),
    IntervalPreset("1m", 1, IntervalUnit.MINUTES),
    IntervalPreset("5m", 5, IntervalUnit.MINUTES),
    IntervalPreset("15m", 15, IntervalUnit.MINUTES),
    IntervalPreset("1h", 1, IntervalUnit.HOURS),
    IntervalPreset("1d", 1, IntervalUnit.DAYS)
)

private val START_QUICK_OFFSETS = listOf(
    StartQuickOffset("+1m", 60_000L),
    StartQuickOffset("+5m", 300_000L),
    StartQuickOffset("+15m", 900_000L),
    StartQuickOffset("+1h", 3_600_000L)
)

@Composable
internal fun MessageComposerSection(
    messageBody: String,
    customSnippets: List<String>,
    onMessageChange: (String) -> Unit,
    onSaveSnippet: (String) -> Unit
) {
    val segmentInfo = remember(messageBody) { SmsSegmentCalculator.analyze(messageBody) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = messageBody,
            onValueChange = { onMessageChange(it.take(1600)) },
            label = { Text("Message Text *") },
            placeholder = { Text("Write the SMS message to send automatically...") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val encodingTag = if (segmentInfo.isUnicode) "Unicode" else "Standard"
            val segWord = if (segmentInfo.segmentCount == 1) "part" else "parts"
            Text(
                text = "${segmentInfo.characterCount} chars • ${segmentInfo.segmentCount} $segWord (${segmentInfo.remainingInCurrentSegment} left, $encodingTag)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val trimmedBody = messageBody.trim()
            val alreadySaved = trimmedBody.isNotEmpty() &&
                (customSnippets.contains(trimmedBody) || PresetSnippets.defaults.contains(trimmedBody))
            if (trimmedBody.isNotEmpty() && !alreadySaved) {
                AssistChip(
                    onClick = { onSaveSnippet(trimmedBody) },
                    leadingIcon = {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Save snippet") }
                )
            }
        }

        val allSnippets = remember(customSnippets) {
            (customSnippets + PresetSnippets.defaults).distinct()
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(allSnippets) { snippet ->
                FilterChip(
                    selected = messageBody.trim() == snippet,
                    onClick = { onMessageChange(snippet) },
                    label = {
                        Text(
                            text = snippet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StartTimeSection(
    isEditing: Boolean,
    quickOffsetMillis: Long?,
    selectedDate: LocalDate,
    selectedTime: LocalTime,
    onSelectQuickOffset: (Long) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Start Time",
            style = MaterialTheme.typography.titleSmall
        )
        if (!isEditing) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                START_QUICK_OFFSETS.forEach { preset ->
                    FilterChip(
                        selected = quickOffsetMillis == preset.offsetMillis,
                        onClick = { onSelectQuickOffset(preset.offsetMillis) },
                        label = { Text(preset.label) }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenDatePicker,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(selectedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
            }
            OutlinedButton(
                onClick = onOpenTimePicker,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(selectedTime.format(DateTimeFormatter.ofPattern("h:mm a")))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun MoreOptionsSection(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    summary: String,
    taskType: ScheduleType,
    minCount: Int,
    countText: String,
    onCountChange: (String) -> Unit,
    intervalValueText: String,
    onIntervalValueChange: (String) -> Unit,
    intervalUnit: IntervalUnit,
    onIntervalUnitChange: (IntervalUnit) -> Unit,
    onSelectIntervalPreset: (Int, IntervalUnit) -> Unit,
    availableSims: List<SimSlotInfo>,
    selectedSimSlot: Int?,
    selectedSubId: Int?,
    onSelectSim: (Int?, Int?) -> Unit,
    stopIfAnswered: Boolean,
    onStopIfAnsweredChange: (Boolean) -> Unit,
    cancelShieldSeconds: Int,
    onCancelShieldChange: (Int) -> Unit,
    chimeEnabled: Boolean,
    onChimeEnabledChange: (Boolean) -> Unit,
    speakerphoneEnabled: Boolean,
    onSpeakerphoneEnabledChange: (Boolean) -> Unit,
    hasSmsPermission: Boolean,
    onOpenReadiness: () -> Unit
) {
    Card(
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "More options",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse options" else "Expand options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Count N
                    Text(
                        text = (if (taskType == ScheduleType.SMS) "Number of Messages" else "Number of Calls") +
                            if (minCount > 1) " — min $minCount" else "",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = countText,
                            onValueChange = { txt ->
                                onCountChange(txt.filter { it.isDigit() }.take(3))
                            },
                            label = { Text("Count") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(100.dp)
                        )
                        listOf(1, 3, 5, 10).filter { it >= minCount }.forEach { presetCount ->
                            FilterChip(
                                selected = countText.toIntOrNull() == presetCount,
                                onClick = { onCountChange(presetCount.toString()) },
                                label = { Text("${presetCount}x") }
                            )
                        }
                    }

                    // Interval Configuration
                    Text(
                        text = if (taskType == ScheduleType.SMS) "Interval Between Messages" else "Interval Between Calls",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        INTERVAL_PRESETS.forEach { preset ->
                            val selected = intervalValueText.toIntOrNull() == preset.value && intervalUnit == preset.unit
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectIntervalPreset(preset.value, preset.unit) },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = intervalValueText,
                            onValueChange = { txt ->
                                onIntervalValueChange(txt.filter { it.isDigit() }.take(4))
                            },
                            label = { Text("Every") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(92.dp)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                            IntervalUnit.entries.forEachIndexed { idx, unit ->
                                SegmentedButton(
                                    selected = intervalUnit == unit,
                                    onClick = { onIntervalUnitChange(unit) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, IntervalUnit.entries.size)
                                ) {
                                    Text(unit.shortLabel)
                                }
                            }
                        }
                    }

                    // Dual SIM Picker
                    if (availableSims.isNotEmpty()) {
                        Text(
                            text = if (taskType == ScheduleType.SMS) "Sending SIM" else "Calling SIM",
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedSimSlot == null && selectedSubId == null,
                                onClick = { onSelectSim(null, null) },
                                label = { Text("System Default") }
                            )
                            availableSims.forEach { sim ->
                                FilterChip(
                                    selected = selectedSubId == sim.subscriptionId,
                                    onClick = { onSelectSim(sim.slotIndex, sim.subscriptionId) },
                                    label = { Text("SIM ${sim.slotIndex + 1} (${sim.displayName})") }
                                )
                            }
                        }
                    }

                    // Call-specific Controls
                    if (taskType == ScheduleType.CALL) {
                        Text(
                            text = "Recurring Call Rule",
                            style = MaterialTheme.typography.titleSmall
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = stopIfAnswered,
                                onClick = { onStopIfAnsweredChange(true) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) {
                                Text("Stop if answered")
                            }
                            SegmentedButton(
                                selected = !stopIfAnswered,
                                onClick = { onStopIfAnsweredChange(false) },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) {
                                Text("Always call N")
                            }
                        }
                        if (stopIfAnswered) {
                            Text(
                                text = "Uses post-call CallLog duration (>0s). Carrier voicemail greetings may count as answered.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "Cancel Shield Countdown",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val shieldChoices = listOf(0 to "Instant", 3 to "3 sec", 5 to "5 sec")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            shieldChoices.forEachIndexed { idx, (sec, label) ->
                                SegmentedButton(
                                    selected = cancelShieldSeconds == sec,
                                    onClick = { onCancelShieldChange(sec) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, shieldChoices.size)
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        ToggleRow(
                            title = "Pre-call alert chime & vibration",
                            subtitle = "Warns you right before the call goes out",
                            checked = chimeEnabled,
                            onCheckedChange = onChimeEnabledChange
                        )
                        ToggleRow(
                            title = "Speakerphone (best effort)",
                            subtitle = "Requests loudspeaker when the call connects",
                            checked = speakerphoneEnabled,
                            onCheckedChange = onSpeakerphoneEnabledChange
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Messages dispatch quietly in background without waking lockscreen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (!hasSmsPermission) {
                                TextButton(onClick = onOpenReadiness) {
                                    Text("Readiness")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleDatePickerDialog(
    selectedDate: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val initUtcMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initUtcMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        onConfirm(
                            Instant.ofEpochMilli(utcMillis)
                                .atZone(ZoneId.of("UTC"))
                                .toLocalDate()
                        )
                    }
                    onDismiss()
                }
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleTimePickerDialog(
    selectedTime: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = selectedTime.hour,
        initialMinute = selectedTime.minute
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Start Time") },
        text = { TimePicker(state = timePickerState) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(LocalTime.of(timePickerState.hour, timePickerState.minute))
                    onDismiss()
                }
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SmsRestrictedSettingsDialog(
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enable SMS in App Info") },
        text = {
            Text(
                "Android blocks sideloaded apps from granting Send SMS directly from the popup.\n\n" +
                    "1. Tap 'Open App Info'\n" +
                    "2. Tap the top-right ⋮ menu -> 'Allow restricted settings'\n" +
                    "3. Open Permissions -> SMS -> Allow."
            )
        },
        confirmButton = {
            Button(onClick = onOpenAppInfo) {
                Text("Open App Info")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later")
            }
        }
    )
}
