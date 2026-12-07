package com.adialer.app.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adialer.app.BuildConfig
import com.adialer.app.data.AppSettings
import com.adialer.app.data.ThemeMode
import com.adialer.app.domain.IntervalUnit
import com.adialer.app.telephony.SimSlotInfo
import com.adialer.app.ui.theme.adialerCardBorder

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    availableSims: List<SimSlotInfo>,
    readiness: DeviceReadinessSnapshot?,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectDefaultCancelShield: (Int) -> Unit,
    onToggleDefaultChime: (Boolean) -> Unit,
    onToggleDefaultSpeakerphone: (Boolean) -> Unit,
    onToggleDefaultStopIfAnswered: (Boolean) -> Unit,
    onSelectDefaultSim: (Int?) -> Unit,
    onChangeDefaultRepeats: (Int) -> Unit,
    onChangeDefaultInterval: (Int, IntervalUnit) -> Unit,
    onAddSnippet: (String) -> Unit,
    onUpdateSnippet: (String, String) -> Unit,
    onRemoveSnippet: (String) -> Unit,
    onToggleDeveloperMode: (Boolean) -> Unit,
    onOpenReadiness: () -> Unit,
    onBack: () -> Unit
) {
    var snippetDialogOldText by remember { mutableStateOf<String?>(null) }
    var showSnippetDialog by remember { mutableStateOf(false) }
    var snippetDraft by remember { mutableStateOf("") }

    if (showSnippetDialog) {
        val isEditing = snippetDialogOldText != null
        AlertDialog(
            onDismissRequest = { showSnippetDialog = false },
            title = { Text(if (isEditing) "Edit Message Snippet" else "Add Message Snippet") },
            text = {
                OutlinedTextField(
                    value = snippetDraft,
                    onValueChange = { snippetDraft = it },
                    label = { Text("Quick message text") },
                    placeholder = { Text("e.g., On my way, reach in 10 mins") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = snippetDraft.isNotBlank(),
                    onClick = {
                        val old = snippetDialogOldText
                        if (old == null) onAddSnippet(snippetDraft) else onUpdateSnippet(old, snippetDraft)
                        showSnippetDialog = false
                    }
                ) {
                    Text(if (isEditing) "Save" else "Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSnippetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SettingsSectionHeader("Appearance")
                Spacer(Modifier.height(8.dp))
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        val modes = listOf(
                            ThemeMode.SYSTEM to "System",
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.DARK to "Dark"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { index, (mode, label) ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size)
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        HorizontalDivider()

                        SettingsSwitchRow(
                            title = "Pure Black AMOLED",
                            subtitle = "Use true #000000 black surfaces in Dark mode to save OLED battery.",
                            checked = settings.amoledBlack,
                            onCheckedChange = onToggleAmoledBlack
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider()
                            SettingsSwitchRow(
                                title = "Dynamic Color",
                                subtitle = "Adapt accent colors from your wallpaper (Material You).",
                                checked = settings.dynamicColor,
                                onCheckedChange = onToggleDynamicColor
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("New Task Defaults")
                Spacer(Modifier.height(8.dp))
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Call Cancel Shield Duration",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        val shieldOptions = listOf(0 to "Instant", 3 to "3 sec", 5 to "5 sec")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            shieldOptions.forEachIndexed { index, (sec, label) ->
                                SegmentedButton(
                                    selected = settings.defaultCancelShieldSeconds == sec,
                                    onClick = { onSelectDefaultCancelShield(sec) },
                                    shape = SegmentedButtonDefaults.itemShape(index, shieldOptions.size)
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default Repeat Count",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Pre-filled number of calls or messages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = { onChangeDefaultRepeats(settings.defaultTotalRepeats - 1) },
                                    enabled = settings.defaultTotalRepeats > 1
                                ) {
                                    Text("-", fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "${settings.defaultTotalRepeats}x",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalIconButton(
                                    onClick = { onChangeDefaultRepeats(settings.defaultTotalRepeats + 1) },
                                    enabled = settings.defaultTotalRepeats < 50
                                ) {
                                    Text("+", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Default Interval",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        onChangeDefaultInterval(
                                            (settings.defaultIntervalValue - 1).coerceAtLeast(1),
                                            settings.defaultIntervalUnit
                                        )
                                    },
                                    enabled = settings.defaultIntervalValue > 1
                                ) {
                                    Text("-", fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "${settings.defaultIntervalValue}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        onChangeDefaultInterval(
                                            settings.defaultIntervalValue + 1,
                                            settings.defaultIntervalUnit
                                        )
                                    }
                                ) {
                                    Text("+", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IntervalUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = settings.defaultIntervalUnit == unit,
                                    onClick = {
                                        onChangeDefaultInterval(settings.defaultIntervalValue, unit)
                                    },
                                    label = { Text(unit.displayName) }
                                )
                            }
                        }

                        if (availableSims.isNotEmpty()) {
                            HorizontalDivider()
                            Text(
                                text = "Default SIM Slot",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = settings.defaultSimSubscriptionId == null,
                                    onClick = { onSelectDefaultSim(null) },
                                    label = { Text("System Default") }
                                )
                                availableSims.forEach { sim ->
                                    FilterChip(
                                        selected = settings.defaultSimSubscriptionId == sim.subscriptionId,
                                        onClick = { onSelectDefaultSim(sim.subscriptionId) },
                                        label = {
                                            Text("SIM ${sim.slotIndex + 1} (${sim.carrierName.ifBlank { sim.displayName }})")
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        SettingsSwitchRow(
                            title = "Pre-call Gentle Chime",
                            subtitle = "Play an audible tone before auto-dialing.",
                            checked = settings.defaultChimeEnabled,
                            onCheckedChange = onToggleDefaultChime
                        )
                        HorizontalDivider()
                        SettingsSwitchRow(
                            title = "Auto-Speakerphone",
                            subtitle = "Route scheduled call audio to loudspeaker.",
                            checked = settings.defaultSpeakerphoneEnabled,
                            onCheckedChange = onToggleDefaultSpeakerphone
                        )
                        HorizontalDivider()
                        SettingsSwitchRow(
                            title = "Stop Early if Answered",
                            subtitle = "Cancel remaining call repeats once someone picks up.",
                            checked = settings.defaultStopIfAnswered,
                            onCheckedChange = onToggleDefaultStopIfAnswered
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsSectionHeader("Saved Message Snippets")
                    OutlinedButton(
                        onClick = {
                            snippetDialogOldText = null
                            snippetDraft = ""
                            showSnippetDialog = true
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Add")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (settings.customSnippets.isEmpty()) {
                            Text(
                                text = "No custom snippets saved yet. Built-in quick templates remain available when composing a scheduled message.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            settings.customSnippets.forEachIndexed { index, snippet ->
                                if (index > 0) HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = snippet,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            snippetDialogOldText = snippet
                                            snippetDraft = snippet
                                            showSnippetDialog = true
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit snippet")
                                    }
                                    IconButton(onClick = { onRemoveSnippet(snippet) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete snippet")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("Device & Developer")
                Spacer(Modifier.height(8.dp))
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenReadiness)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Device Readiness & Permissions",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    val statusText = when {
                                        readiness == null -> "Inspect permissions and battery rules"
                                        readiness.allRequiredReady -> "Required call permissions granted"
                                        else -> "${readiness.requiredGrantedCount}/${readiness.requiredCount} required ready"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (readiness?.allRequiredReady == false) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }

                        HorizontalDivider()

                        SettingsSwitchRow(
                            title = "Developer Mode",
                            subtitle = "Enable 10s quick tests, diagnostic traces tab, and diagnostic text export.",
                            checked = settings.developerMode,
                            onCheckedChange = onToggleDeveloperMode
                        )
                    }
                }
            }

            item {
                SettingsSectionHeader("About")
                Spacer(Modifier.height(8.dp))
                Card(
                    border = adialerCardBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ADialer v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "100% offline • Zero internet permissions • Private device storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
