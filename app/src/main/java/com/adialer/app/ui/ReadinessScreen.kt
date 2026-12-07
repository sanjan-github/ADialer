package com.adialer.app.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adialer.app.ui.theme.adialerCardBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadinessScreen(
    snapshot: DeviceReadinessSnapshot,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var activeRuntimePermission by remember { mutableStateOf<String?>(null) }
    var restrictedPermissionGuide by remember { mutableStateOf<String?>(null) }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val attempted = activeRuntimePermission
        activeRuntimePermission = null
        if (!granted && attempted != null && ReadinessHelper.shouldGuideToRestrictedSettings(context, attempted)) {
            restrictedPermissionGuide = attempted
        }
        onRefresh()
    }

    if (restrictedPermissionGuide != null) {
        AlertDialog(
            onDismissRequest = { restrictedPermissionGuide = null },
            title = { Text("Enable in App Info") },
            text = {
                Text(
                    "Android blocks sideloaded apps or permanently denied runtime permissions from the prompt.\n\n" +
                        "1. Tap 'Open App Info'\n" +
                        "2. Tap the top-right ⋮ menu -> 'Allow restricted settings' (if shown)\n" +
                        "3. Open Permissions and allow it manually."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        restrictedPermissionGuide = null
                        ReadinessHelper.openAppDetailsSettings(context)
                    }
                ) {
                    Text("Open App Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { restrictedPermissionGuide = null }) {
                    Text("Later")
                }
            }
        )
    }

    val requiredItems = snapshot.items.filter { it.isRequired }
    val optionalItems = snapshot.items.filter { !it.isRequired }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Readiness") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val containerColor = if (snapshot.allRequiredReady) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
                val contentColor = if (snapshot.allRequiredReady) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = containerColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (snapshot.allRequiredReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (snapshot.allRequiredReady) {
                                    "Ready for scheduled calls"
                                } else {
                                    "Required permissions needed (${snapshot.requiredGrantedCount}/${snapshot.requiredCount})"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = contentColor
                            )
                            Text(
                                text = if (snapshot.allRecommendedReady) {
                                    "All required and recommended checks passed."
                                } else {
                                    "Grant missing items below so scheduled calls work even when locked."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor
                            )
                        }
                    }
                }
            }

            if (snapshot.needsRestrictedSettingsHint) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Sideloaded APK Tip (Android ${Build.VERSION.RELEASE})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "If 'Send SMS Messages', 'Full-Screen Alerts', or 'Display over other apps' appears greyed out or blocked:\n" +
                                    "1. Tap 'Open App Info' below\n" +
                                    "2. Tap the 3-dot menu (top-right corner)\n" +
                                    "3. Choose 'Allow restricted settings'\n" +
                                    "4. Return here and enable the permission.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(onClick = { ReadinessHelper.openAppDetailsSettings(context) }) {
                                Text("Open App Info")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Required for Scheduled Calling",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            items(requiredItems, key = { it.id }) { item ->
                ReadinessCheckRow(
                    item = item,
                    onFix = {
                        val perm = item.runtimePermission
                        if (item.actionKind == CheckActionKind.RUNTIME_PERMISSION && perm != null) {
                            activeRuntimePermission = perm
                            runtimePermissionLauncher.launch(perm)
                        } else {
                            ReadinessHelper.openSettingsFor(context, item.actionKind)
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recommended Safeguards & Optional Features",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            items(optionalItems, key = { it.id }) { item ->
                ReadinessCheckRow(
                    item = item,
                    onFix = {
                        val perm = item.runtimePermission
                        if (item.actionKind == CheckActionKind.RUNTIME_PERMISSION && perm != null) {
                            activeRuntimePermission = perm
                            runtimePermissionLauncher.launch(perm)
                        } else {
                            ReadinessHelper.openSettingsFor(context, item.actionKind)
                        }
                    }
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = snapshot.oemGuidanceTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        snapshot.oemGuidanceSteps.forEach { step ->
                            Text(
                                text = "• $step",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Note: While a call is scheduled, Android displays an alarm icon in your status bar (from AlarmManager.setAlarmClock) so the OS wakes reliably out of Doze.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessCheckRow(
    item: ReadinessCheckItem,
    onFix: () -> Unit
) {
    Card(
        border = adialerCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (item.isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = if (item.isGranted) "Granted" else "Missing",
                tint = if (item.isGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.isGranted) {
                Button(onClick = onFix) {
                    Text("Fix")
                }
            }
        }
    }
}
