package com.adialer.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.scheduler.SaveScheduleResult
import com.adialer.app.telephony.SimSlotInfo
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private data class IntervalPreset(val label: String, val value: Int, val unit: IntervalUnit)

private val INTERVAL_PRESETS = listOf(
    IntervalPreset("10s", 10, IntervalUnit.SECONDS),
    IntervalPreset("30s", 30, IntervalUnit.SECONDS),
    IntervalPreset("1m", 1, IntervalUnit.MINUTES),
    IntervalPreset("5m", 5, IntervalUnit.MINUTES),
    IntervalPreset("15m", 15, IntervalUnit.MINUTES),
    IntervalPreset("1h", 1, IntervalUnit.HOURS),
    IntervalPreset("1d", 1, IntervalUnit.DAYS)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorSheet(
    editingSchedule: ScheduleEntity?,
    initialTestIn10s: Boolean,
    availableSims: List<SimSlotInfo>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onResolveContactUri: suspend (android.net.Uri) -> Pair<String?, String?>,
    onSave: suspend (
        editingId: Long?,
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
    ) -> SaveScheduleResult
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val zone = ZoneId.systemDefault()
    val initialDateTime = remember(editingSchedule) {
        val baseMillis = editingSchedule?.nextTriggerAtMillis
            ?: editingSchedule?.startAtMillis
            ?: (System.currentTimeMillis() + 2L * 60_000L)
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(baseMillis), zone)
    }

    var contactName by remember(editingSchedule) { mutableStateOf(editingSchedule?.contactName.orEmpty()) }
    var phoneRaw by remember(editingSchedule) { mutableStateOf(editingSchedule?.phoneNumberRaw.orEmpty()) }
    var testIn10sMode by remember(editingSchedule, initialTestIn10s) {
        mutableStateOf(editingSchedule == null && initialTestIn10s)
    }
    var selectedDate by remember(editingSchedule) { mutableStateOf(initialDateTime.toLocalDate()) }
    var selectedTime by remember(editingSchedule) {
        mutableStateOf(LocalTime.of(initialDateTime.hour, initialDateTime.minute))
    }

    val minCount = if (editingSchedule != null && editingSchedule.status == ScheduleStatus.ACTIVE) {
        editingSchedule.completedCalls + 1
    } else {
        1
    }

    var callCountText by remember(editingSchedule, initialTestIn10s) {
        val defaultN = when {
            editingSchedule != null -> editingSchedule.totalCalls
            initialTestIn10s -> 1
            else -> 3
        }
        mutableStateOf(defaultN.toString())
    }

    val (initVal, initUnit) = remember(editingSchedule) {
        decomposeInterval(editingSchedule?.intervalMillis ?: 60_000L)
    }
    var intervalValueText by remember(editingSchedule) { mutableStateOf(initVal.toString()) }
    var intervalUnit by remember(editingSchedule) { mutableStateOf(initUnit) }
    var stopIfAnswered by remember(editingSchedule) {
        mutableStateOf(editingSchedule?.stopIfAnswered ?: true)
    }
    var selectedSimSlot by remember(editingSchedule) {
        mutableStateOf(editingSchedule?.simSlotIndex)
    }
    var selectedSubId by remember(editingSchedule) {
        mutableStateOf(editingSchedule?.subscriptionId)
    }
    var chimeEnabled by remember(editingSchedule) {
        mutableStateOf(editingSchedule?.chimeEnabled ?: true)
    }
    var speakerphoneEnabled by remember(editingSchedule) {
        mutableStateOf(editingSchedule?.speakerphoneEnabled ?: false)
    }
    var cancelShieldEnabled by remember(editingSchedule) {
        mutableStateOf((editingSchedule?.cancelShieldSeconds ?: 3) > 0)
    }

    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val contactPickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            scope.launch {
                val (pickedName, pickedNumber) = onResolveContactUri(uri)
                if (!pickedNumber.isNullOrBlank()) {
                    phoneRaw = pickedNumber
                    if (!pickedName.isNullOrBlank()) {
                        contactName = pickedName
                    }
                    errorText = null
                } else {
                    errorText = "Selected contact has no readable phone number"
                }
            }
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactPickLauncher.launch(
                Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            )
        } else {
            errorText = "Contacts permission denied — type the phone number manually"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingSchedule == null) "Schedule Recurring Call" else "Edit Schedule",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Quick Test in 10s Banner
            Card(
                onClick = {
                    val next = !testIn10sMode
                    testIn10sMode = next
                    if (next) {
                        callCountText = minCount.toString()
                    }
                },
                colors = CardDefaults.cardColors(
                    containerColor = if (testIn10sMode) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Test in 10s (Quick Check)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (testIn10sMode) {
                                "Places a real carrier call 10 seconds after Save (default N=$minCount)."
                            } else {
                                "Tap to fire a real call 10s after saving."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = testIn10sMode,
                        onCheckedChange = {
                            testIn10sMode = it
                            if (it) callCountText = minCount.toString()
                        }
                    )
                }
            }

            // Contact Phone + Name
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = phoneRaw,
                    onValueChange = {
                        phoneRaw = it
                        errorText = null
                    },
                    label = { Text("Phone Number *") },
                    placeholder = { Text("+1 555 123 4567") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val hasContacts = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasContacts) {
                            contactPickLauncher.launch(
                                Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                            )
                        } else {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    modifier = Modifier.height(54.dp)
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = "Pick contact")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick")
                }
            }

            OutlinedTextField(
                value = contactName,
                onValueChange = { contactName = it },
                label = { Text("Contact Name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Date & Time Pickers
            if (!testIn10sMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(selectedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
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

            // Call Count N
            Text(
                text = "Number of Calls (N)" + if (minCount > 1) " — min $minCount" else "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = callCountText,
                    onValueChange = { txt ->
                        callCountText = txt.filter { it.isDigit() }.take(3)
                        errorText = null
                    },
                    label = { Text("Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(100.dp)
                )
                listOf(1, 3, 5, 10).filter { it >= minCount }.forEach { presetCount ->
                    FilterChip(
                        selected = callCountText.toIntOrNull() == presetCount,
                        onClick = { callCountText = presetCount.toString() },
                        label = { Text("${presetCount}x") }
                    )
                }
            }

            // Interval Configuration
            Text(
                text = "Interval Between Calls",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                INTERVAL_PRESETS.forEach { preset ->
                    val selected = intervalValueText.toIntOrNull() == preset.value && intervalUnit == preset.unit
                    FilterChip(
                        selected = selected,
                        onClick = {
                            intervalValueText = preset.value.toString()
                            intervalUnit = preset.unit
                            errorText = null
                        },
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
                        intervalValueText = txt.filter { it.isDigit() }.take(4)
                        errorText = null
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
                            onClick = { intervalUnit = unit },
                            shape = SegmentedButtonDefaults.itemShape(idx, IntervalUnit.entries.size)
                        ) {
                            Text(unit.shortLabel)
                        }
                    }
                }
            }

            // Hybrid Stop Policy
            Text(
                text = "Recurring Call Rule",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = stopIfAnswered,
                    onClick = { stopIfAnswered = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Stop if answered")
                }
                SegmentedButton(
                    selected = !stopIfAnswered,
                    onClick = { stopIfAnswered = false },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Always call N")
                }
            }
            if (stopIfAnswered) {
                Text(
                    text = "Uses post-call CallLog duration (>0s). Note: carrier voicemail greetings >0s can count as answered.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Dual SIM Picker
            if (availableSims.isNotEmpty()) {
                Text(
                    text = "Calling SIM",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedSimSlot == null && selectedSubId == null,
                        onClick = {
                            selectedSimSlot = null
                            selectedSubId = null
                        },
                        label = { Text("System Default") }
                    )
                    availableSims.forEach { sim ->
                        FilterChip(
                            selected = selectedSubId == sim.subscriptionId,
                            onClick = {
                                selectedSimSlot = sim.slotIndex
                                selectedSubId = sim.subscriptionId
                            },
                            label = { Text("SIM ${sim.slotIndex + 1} (${sim.displayName})") }
                        )
                    }
                }
            }

            // Behavior Toggles
            ToggleRow(
                title = "3-second Cancel Shield",
                subtitle = "Shows a 3s countdown over lockscreen before dialing",
                checked = cancelShieldEnabled,
                onCheckedChange = { cancelShieldEnabled = it }
            )
            ToggleRow(
                title = "Pre-call alert chime & vibration",
                subtitle = "Warns you right before the call goes out",
                checked = chimeEnabled,
                onCheckedChange = { chimeEnabled = it }
            )
            ToggleRow(
                title = "Speakerphone (best effort)",
                subtitle = "Requests speakerphone when call connects (OEM dependent)",
                checked = speakerphoneEnabled,
                onCheckedChange = { speakerphoneEnabled = it }
            )

            val err = errorText
            if (err != null) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        val n = callCountText.toIntOrNull()
                        val intervalVal = intervalValueText.toLongOrNull()
                        if (n == null || n < minCount) {
                            errorText = "Enter at least $minCount call(s)"
                            return@Button
                        }
                        if (intervalVal == null || intervalVal <= 0L) {
                            errorText = "Enter a valid interval greater than 0"
                            return@Button
                        }
                        val intervalMillis = intervalVal * intervalUnit.unitMillis
                        val requestedStartAt = if (testIn10sMode) {
                            System.currentTimeMillis() + 10_000L
                        } else {
                            ZonedDateTime.of(selectedDate, selectedTime, zone).toInstant().toEpochMilli()
                        }

                        scope.launch {
                            val res = onSave(
                                editingSchedule?.id,
                                contactName.takeIf { it.isNotBlank() },
                                phoneRaw,
                                requestedStartAt,
                                n,
                                intervalMillis,
                                stopIfAnswered,
                                selectedSimSlot,
                                selectedSubId,
                                chimeEnabled,
                                speakerphoneEnabled,
                                if (cancelShieldEnabled) 3 else 0
                            )
                            when (res) {
                                is SaveScheduleResult.Created,
                                SaveScheduleResult.Updated -> onDismiss()
                                is SaveScheduleResult.Error -> errorText = res.message
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isSaving) "Saving..." else if (testIn10sMode) "Arm 10s Test" else "Save Schedule")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePicker) {
        val initUtcMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            selectedDate = Instant.ofEpochMilli(utcMillis)
                                .atZone(ZoneId.of("UTC"))
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Start Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ToggleRow(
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

private fun decomposeInterval(millis: Long): Pair<Int, IntervalUnit> = when {
    millis >= 86_400_000L && millis % 86_400_000L == 0L -> (millis / 86_400_000L).toInt() to IntervalUnit.DAYS
    millis >= 3_600_000L && millis % 3_600_000L == 0L -> (millis / 3_600_000L).toInt() to IntervalUnit.HOURS
    millis >= 60_000L && millis % 60_000L == 0L -> (millis / 60_000L).toInt() to IntervalUnit.MINUTES
    else -> (millis / 1_000L).coerceAtLeast(1L).toInt() to IntervalUnit.SECONDS
}
