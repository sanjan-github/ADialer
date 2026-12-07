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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.adialer.app.data.AppSettings
import com.adialer.app.data.PresetSnippets
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.domain.SmsSegmentCalculator
import com.adialer.app.scheduler.SaveScheduleResult
import com.adialer.app.telephony.SimSlotInfo
import com.adialer.app.ui.theme.adialerCardBorder
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private data class IntervalPreset(val label: String, val value: Int, val unit: IntervalUnit)
private data class StartQuickOffset(val label: String, val offsetMillis: Long, val devOnly: Boolean = false)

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
    StartQuickOffset("+10s", 10_000L, devOnly = true),
    StartQuickOffset("+1m", 60_000L),
    StartQuickOffset("+5m", 300_000L),
    StartQuickOffset("+15m", 900_000L),
    StartQuickOffset("+1h", 3_600_000L)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorSheet(
    initialDraft: ScheduleDraft,
    editingSchedule: ScheduleEntity?,
    settings: AppSettings,
    availableSims: List<SimSlotInfo>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onResolveContactUri: suspend (android.net.Uri) -> Pair<String?, String?>,
    onSaveSnippet: (String) -> Unit,
    onOpenReadiness: () -> Unit,
    onSave: suspend (ScheduleDraft) -> SaveScheduleResult
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = ZoneId.systemDefault()

    val isEditing = editingSchedule != null

    val initialDateTime = remember(initialDraft) {
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(initialDraft.startAtMillis), zone)
    }

    var taskType by remember(initialDraft) { mutableStateOf(initialDraft.taskType) }
    var contactName by remember(initialDraft) { mutableStateOf(initialDraft.contactName.orEmpty()) }
    var phoneRaw by remember(initialDraft) { mutableStateOf(initialDraft.phoneRaw) }
    var messageBody by remember(initialDraft) { mutableStateOf(initialDraft.messageBody) }
    var quickOffsetMillis by remember(initialDraft) { mutableStateOf(initialDraft.quickOffsetMillis) }
    var isTestMode by remember(initialDraft) { mutableStateOf(initialDraft.isTest && settings.developerMode && !isEditing) }
    var selectedDate by remember(initialDraft) { mutableStateOf(initialDateTime.toLocalDate()) }
    var selectedTime by remember(initialDraft) {
        mutableStateOf(LocalTime.of(initialDateTime.hour, initialDateTime.minute))
    }

    val minCount = if (editingSchedule != null && editingSchedule.status == ScheduleStatus.ACTIVE) {
        editingSchedule.completedCalls + 1
    } else {
        1
    }

    var countText by remember(initialDraft) { mutableStateOf(initialDraft.totalCount.toString()) }
    var intervalValueText by remember(initialDraft) { mutableStateOf(initialDraft.intervalValue.toString()) }
    var intervalUnit by remember(initialDraft) { mutableStateOf(initialDraft.intervalUnit) }
    var stopIfAnswered by remember(initialDraft) { mutableStateOf(initialDraft.stopIfAnswered) }
    var selectedSimSlot by remember(initialDraft) { mutableStateOf(initialDraft.simSlotIndex) }
    var selectedSubId by remember(initialDraft) { mutableStateOf(initialDraft.subscriptionId) }
    var chimeEnabled by remember(initialDraft) { mutableStateOf(initialDraft.chimeEnabled) }
    var speakerphoneEnabled by remember(initialDraft) { mutableStateOf(initialDraft.speakerphoneEnabled) }
    var cancelShieldSeconds by remember(initialDraft) { mutableIntStateOf(initialDraft.cancelShieldSeconds) }

    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showSmsRestrictedGuide by remember { mutableStateOf(false) }

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.SEND_SMS
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSmsPermission = granted
        if (!granted && ReadinessHelper.shouldGuideToRestrictedSettings(context, Manifest.permission.SEND_SMS)) {
            showSmsRestrictedGuide = true
        }
    }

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
            errorText = "Contacts permission denied — enter the number manually"
        }
    }

    if (showSmsRestrictedGuide) {
        AlertDialog(
            onDismissRequest = { showSmsRestrictedGuide = false },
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
                Button(
                    onClick = {
                        showSmsRestrictedGuide = false
                        ReadinessHelper.openAppDetailsSettings(context)
                    }
                ) {
                    Text("Open App Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSmsRestrictedGuide = false }) {
                    Text("Later")
                }
            }
        )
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
            val noun = if (taskType == ScheduleType.SMS) "Message" else "Call"
            Text(
                text = when {
                    isEditing -> "Edit $noun Schedule"
                    isTestMode -> "Quick 10s $noun Test"
                    else -> "Schedule $noun"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Call | Message Mode Switch (locked when editing an existing task)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = taskType == ScheduleType.CALL,
                    enabled = !isEditing,
                    onClick = {
                        taskType = ScheduleType.CALL
                        errorText = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Call")
                }
                SegmentedButton(
                    selected = taskType == ScheduleType.SMS,
                    enabled = !isEditing,
                    onClick = {
                        taskType = ScheduleType.SMS
                        errorText = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Message")
                }
            }

            // Inline SMS Permission Guard
            if (taskType == ScheduleType.SMS && !hasSmsPermission) {
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Send SMS permission needed",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Grant SMS access so scheduled messages dispatch automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        FilledTonalButton(
                            onClick = { smsPermissionLauncher.launch(Manifest.permission.SEND_SMS) }
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }

            // Developer-only 10s Test toggle
            if (settings.developerMode && !isEditing) {
                Card(
                    onClick = {
                        val next = !isTestMode
                        isTestMode = next
                        if (next) {
                            quickOffsetMillis = 10_000L
                            countText = minCount.toString()
                        } else if (quickOffsetMillis == 10_000L) {
                            quickOffsetMillis = null
                        }
                    },
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isTestMode) {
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
                                text = "Developer Quick Test (10s)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isTestMode) {
                                    "Fires 10s after Save and tags entry as a Developer test."
                                } else {
                                    "Toggle to run an isolated 10s test."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = isTestMode,
                            onCheckedChange = { checked ->
                                isTestMode = checked
                                if (checked) {
                                    quickOffsetMillis = 10_000L
                                    countText = minCount.toString()
                                } else if (quickOffsetMillis == 10_000L) {
                                    quickOffsetMillis = null
                                }
                            }
                        )
                    }
                }
            }

            // Phone + Contact Picker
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

            // Message Body + Segment Counter + Quick Snippets (SMS mode)
            if (taskType == ScheduleType.SMS) {
                val segmentInfo = remember(messageBody) { SmsSegmentCalculator.analyze(messageBody) }
                OutlinedTextField(
                    value = messageBody,
                    onValueChange = {
                        messageBody = it.take(1600)
                        errorText = null
                    },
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
                        (settings.customSnippets.contains(trimmedBody) || PresetSnippets.defaults.contains(trimmedBody))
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

                val allSnippets = remember(settings.customSnippets) {
                    (settings.customSnippets + PresetSnippets.defaults).distinct()
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(allSnippets) { snippet ->
                        FilterChip(
                            selected = messageBody.trim() == snippet,
                            onClick = {
                                messageBody = snippet
                                errorText = null
                            },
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

            // Start Time & Quick Offset Chips
            if (!isTestMode) {
                Text(
                    text = "Start Time",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!isEditing) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        START_QUICK_OFFSETS
                            .filter { !it.devOnly || settings.developerMode }
                            .forEach { preset ->
                                FilterChip(
                                    selected = quickOffsetMillis == preset.offsetMillis,
                                    onClick = {
                                        quickOffsetMillis = preset.offsetMillis
                                        val preview = ZonedDateTime.ofInstant(
                                            Instant.ofEpochMilli(System.currentTimeMillis() + preset.offsetMillis),
                                            zone
                                        )
                                        selectedDate = preview.toLocalDate()
                                        selectedTime = LocalTime.of(preview.hour, preview.minute)
                                        errorText = null
                                    },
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

            // Count N
            Text(
                text = (if (taskType == ScheduleType.SMS) "Number of Messages" else "Number of Calls") +
                    if (minCount > 1) " — min $minCount" else "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = countText,
                    onValueChange = { txt ->
                        countText = txt.filter { it.isDigit() }.take(3)
                        errorText = null
                    },
                    label = { Text("Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(100.dp)
                )
                listOf(1, 3, 5, 10).filter { it >= minCount }.forEach { presetCount ->
                    FilterChip(
                        selected = countText.toIntOrNull() == presetCount,
                        onClick = { countText = presetCount.toString() },
                        label = { Text("${presetCount}x") }
                    )
                }
            }

            // Interval Configuration
            Text(
                text = if (taskType == ScheduleType.SMS) "Interval Between Messages" else "Interval Between Calls",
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

            // Dual SIM Picker (applies to both Call and SMS)
            if (availableSims.isNotEmpty()) {
                Text(
                    text = if (taskType == ScheduleType.SMS) "Sending SIM" else "Calling SIM",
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

            // Call-specific Controls
            if (taskType == ScheduleType.CALL) {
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
                        text = "Uses post-call CallLog duration (>0s). Carrier voicemail greetings may count as answered.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Cancel Shield Countdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                val shieldChoices = listOf(0 to "Instant", 3 to "3 sec", 5 to "5 sec")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    shieldChoices.forEachIndexed { idx, (sec, label) ->
                        SegmentedButton(
                            selected = cancelShieldSeconds == sec,
                            onClick = { cancelShieldSeconds = sec },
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
                    onCheckedChange = { chimeEnabled = it }
                )
                ToggleRow(
                    title = "Speakerphone (best effort)",
                    subtitle = "Requests loudspeaker when the call connects",
                    checked = speakerphoneEnabled,
                    onCheckedChange = { speakerphoneEnabled = it }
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
                        val n = countText.toIntOrNull()
                        val intervalVal = intervalValueText.toIntOrNull()
                        if (n == null || n < minCount) {
                            errorText = "Enter at least $minCount ${noun.lowercase()}(s)"
                            return@Button
                        }
                        if (intervalVal == null || intervalVal <= 0) {
                            errorText = "Enter a valid interval greater than 0"
                            return@Button
                        }
                        if (taskType == ScheduleType.SMS && messageBody.isBlank()) {
                            errorText = "Enter a message to schedule"
                            return@Button
                        }
                        val explicitStartMillis = ZonedDateTime.of(selectedDate, selectedTime, zone)
                            .toInstant()
                            .toEpochMilli()

                        val finalDraft = ScheduleDraft(
                            editingScheduleId = editingSchedule?.id,
                            taskType = taskType,
                            contactName = contactName.takeIf { it.isNotBlank() },
                            phoneRaw = phoneRaw,
                            messageBody = if (taskType == ScheduleType.SMS) messageBody else "",
                            startAtMillis = explicitStartMillis,
                            totalCount = n,
                            intervalValue = intervalVal,
                            intervalUnit = intervalUnit,
                            stopIfAnswered = if (taskType == ScheduleType.SMS) false else stopIfAnswered,
                            simSlotIndex = selectedSimSlot,
                            subscriptionId = selectedSubId,
                            chimeEnabled = if (taskType == ScheduleType.SMS) false else chimeEnabled,
                            speakerphoneEnabled = if (taskType == ScheduleType.SMS) false else speakerphoneEnabled,
                            cancelShieldSeconds = if (taskType == ScheduleType.SMS) 0 else cancelShieldSeconds,
                            isTest = isTestMode,
                            quickOffsetMillis = if (!isEditing && isTestMode) 10_000L else if (!isEditing) quickOffsetMillis else null
                        )

                        scope.launch {
                            when (val res = onSave(finalDraft)) {
                                is SaveScheduleResult.Created,
                                SaveScheduleResult.Updated -> onDismiss()
                                is SaveScheduleResult.Error -> errorText = res.message
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            isSaving -> "Saving..."
                            isTestMode -> "Arm 10s Test"
                            isEditing -> "Save Changes"
                            else -> "Schedule $noun"
                        }
                    )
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
                            quickOffsetMillis = null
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
                        quickOffsetMillis = null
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
