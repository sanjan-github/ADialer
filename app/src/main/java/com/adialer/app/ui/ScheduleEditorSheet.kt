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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.adialer.app.data.AppSettings
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import com.adialer.app.scheduler.SaveScheduleResult
import com.adialer.app.telephony.SimSlotInfo
import com.adialer.app.ui.editor.MessageComposerSection
import com.adialer.app.ui.editor.MoreOptionsSection
import com.adialer.app.ui.editor.ScheduleDatePickerDialog
import com.adialer.app.ui.editor.ScheduleTimePickerDialog
import com.adialer.app.ui.editor.SmsRestrictedSettingsDialog
import com.adialer.app.ui.editor.StartTimeSection
import com.adialer.app.ui.theme.adialerCardBorder
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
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

    var moreOptionsExpanded by remember(initialDraft) {
        mutableStateOf(isEditing && initialDraft.totalCount > 1)
    }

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

    val noun = if (taskType == ScheduleType.SMS) "Message" else "Call"
    val parsedCount = countText.toIntOrNull() ?: 1
    val optionsSummary = buildString {
        append("$parsedCount ")
        append(if (parsedCount == 1) noun.lowercase() else "${noun.lowercase()}s")
        if (parsedCount > 1) {
            append(" • every $intervalValueText${intervalUnit.shortLabel}")
        }
        val simLabel = availableSims.firstOrNull { it.subscriptionId == selectedSubId }
            ?.let { "SIM ${it.slotIndex + 1}" }
            ?: "Default SIM"
        append(" • $simLabel")
        if (taskType == ScheduleType.CALL) {
            append(" • ")
            append(if (cancelShieldSeconds == 0) "Instant" else "${cancelShieldSeconds}s shield")
        }
    }

    fun submitSchedule() {
        val n = countText.toIntOrNull()
        val intervalVal = intervalValueText.toIntOrNull()
        if (n == null || n < minCount) {
            moreOptionsExpanded = true
            errorText = "Enter at least $minCount ${noun.lowercase()}(s)"
            return
        }
        if (intervalVal == null || intervalVal <= 0) {
            moreOptionsExpanded = true
            errorText = "Enter a valid interval greater than 0"
            return
        }
        if (taskType == ScheduleType.SMS && messageBody.isBlank()) {
            errorText = "Enter a message to schedule"
            return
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
            isTest = false,
            quickOffsetMillis = if (!isEditing) quickOffsetMillis else null
        )

        scope.launch {
            when (val res = onSave(finalDraft)) {
                is SaveScheduleResult.Created,
                SaveScheduleResult.Updated -> onDismiss()
                is SaveScheduleResult.Error -> errorText = res.message
            }
        }
    }

    if (showSmsRestrictedGuide) {
        SmsRestrictedSettingsDialog(
            onOpenAppInfo = {
                showSmsRestrictedGuide = false
                ReadinessHelper.openAppDetailsSettings(context)
            },
            onDismiss = { showSmsRestrictedGuide = false }
        )
    }

    if (showDatePicker) {
        ScheduleDatePickerDialog(
            selectedDate = selectedDate,
            onConfirm = { picked ->
                selectedDate = picked
                quickOffsetMillis = null
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showTimePicker) {
        ScheduleTimePickerDialog(
            selectedTime = selectedTime,
            onConfirm = { picked ->
                selectedTime = picked
                quickOffsetMillis = null
            },
            onDismiss = { showTimePicker = false }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                    title = {
                        Text(
                            text = if (isEditing) "Edit $noun" else "New $noun",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        Button(
                            enabled = !isSaving,
                            onClick = ::submitSchedule,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                when {
                                    isSaving -> "Saving..."
                                    isEditing -> "Save"
                                    else -> "Schedule"
                                }
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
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
                        placeholder = { Text("+91 98765 43210") },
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

                // Message Composer (SMS mode)
                if (taskType == ScheduleType.SMS) {
                    MessageComposerSection(
                        messageBody = messageBody,
                        customSnippets = settings.customSnippets,
                        onMessageChange = {
                            messageBody = it
                            errorText = null
                        },
                        onSaveSnippet = onSaveSnippet
                    )
                }

                // Start Time
                StartTimeSection(
                    isEditing = isEditing,
                    quickOffsetMillis = quickOffsetMillis,
                    selectedDate = selectedDate,
                    selectedTime = selectedTime,
                    onSelectQuickOffset = { offset ->
                        quickOffsetMillis = offset
                        val preview = ZonedDateTime.ofInstant(
                            Instant.ofEpochMilli(System.currentTimeMillis() + offset),
                            zone
                        )
                        selectedDate = preview.toLocalDate()
                        selectedTime = LocalTime.of(preview.hour, preview.minute)
                        errorText = null
                    },
                    onOpenDatePicker = { showDatePicker = true },
                    onOpenTimePicker = { showTimePicker = true }
                )

                // Expandable More Options
                MoreOptionsSection(
                    expanded = moreOptionsExpanded,
                    onToggleExpanded = { moreOptionsExpanded = !moreOptionsExpanded },
                    summary = optionsSummary,
                    taskType = taskType,
                    minCount = minCount,
                    countText = countText,
                    onCountChange = {
                        countText = it
                        errorText = null
                    },
                    intervalValueText = intervalValueText,
                    onIntervalValueChange = {
                        intervalValueText = it
                        errorText = null
                    },
                    intervalUnit = intervalUnit,
                    onIntervalUnitChange = { intervalUnit = it },
                    onSelectIntervalPreset = { value, unit ->
                        intervalValueText = value.toString()
                        intervalUnit = unit
                        errorText = null
                    },
                    availableSims = availableSims,
                    selectedSimSlot = selectedSimSlot,
                    selectedSubId = selectedSubId,
                    onSelectSim = { slot, sub ->
                        selectedSimSlot = slot
                        selectedSubId = sub
                    },
                    stopIfAnswered = stopIfAnswered,
                    onStopIfAnsweredChange = { stopIfAnswered = it },
                    cancelShieldSeconds = cancelShieldSeconds,
                    onCancelShieldChange = { cancelShieldSeconds = it },
                    chimeEnabled = chimeEnabled,
                    onChimeEnabledChange = { chimeEnabled = it },
                    speakerphoneEnabled = speakerphoneEnabled,
                    onSpeakerphoneEnabledChange = { speakerphoneEnabled = it },
                    hasSmsPermission = hasSmsPermission,
                    onOpenReadiness = onOpenReadiness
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

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
