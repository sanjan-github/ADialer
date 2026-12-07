package com.adialer.app.ui

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.adialer.app.ADialerApplication
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.data.ThemeMode
import com.adialer.app.scheduler.PendingIntentFactory
import com.adialer.app.ui.theme.ADialerTheme

private object Routes {
    const val SCHEDULES = "schedules"
    const val READINESS = "readiness"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var openReadinessSignal by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val initialSettings = (application as ADialerApplication).container.settingsRepository.current
        val initialDark = when (initialSettings.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        enableEdgeToEdge(
            statusBarStyle = if (initialDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
            navigationBarStyle = if (initialDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        )
        super.onCreate(savedInstanceState)
        val startInReadiness = intent?.getBooleanExtra(PendingIntentFactory.EXTRA_OPEN_READINESS, false) == true

        setContent {
            val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
            val attemptHistory by viewModel.attemptHistory.collectAsStateWithLifecycle()
            val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
            val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

            val settings = dashboardState.settings
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }

            ADialerTheme(
                darkTheme = darkTheme,
                amoledBlack = settings.amoledBlack,
                dynamicColor = settings.dynamicColor
            ) {
                val navController = rememberNavController()
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(openReadinessSignal) {
                    if (openReadinessSignal) {
                        openReadinessSignal = false
                        navController.navigate(Routes.READINESS) {
                            launchSingleTop = true
                        }
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshEnvironment()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                var editorDraft by remember { mutableStateOf<ScheduleDraft?>(null) }
                var editingSchedule by remember { mutableStateOf<ScheduleEntity?>(null) }

                NavHost(
                    navController = navController,
                    startDestination = if (startInReadiness) Routes.READINESS else Routes.SCHEDULES
                ) {
                    composable(Routes.SCHEDULES) {
                        SchedulesScreen(
                            uiState = dashboardState,
                            onSelectFilter = viewModel::setFilter,
                            onOpenReadiness = { navController.navigate(Routes.READINESS) },
                            onOpenLogs = { navController.navigate(Routes.LOGS) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onNewSchedule = { testIn10s ->
                                viewModel.refreshEnvironment()
                                editingSchedule = null
                                editorDraft = ScheduleDraft.blank(
                                    settings = dashboardState.settings,
                                    availableSims = dashboardState.availableSims,
                                    nowMillis = System.currentTimeMillis(),
                                    isTest = testIn10s
                                )
                            },
                            onRepeatSchedule = { sourceSchedule ->
                                viewModel.refreshEnvironment()
                                editingSchedule = null
                                editorDraft = ScheduleDraft.fromRepeat(
                                    entity = sourceSchedule,
                                    availableSims = dashboardState.availableSims,
                                    nowMillis = System.currentTimeMillis()
                                )
                            },
                            onEditSchedule = { item ->
                                viewModel.refreshEnvironment()
                                editingSchedule = item.schedule
                                editorDraft = ScheduleDraft.fromEditing(item.schedule)
                            },
                            onTogglePauseResume = viewModel::togglePauseResume,
                            onSkipNext = viewModel::skipNextAttempt,
                            onStopSequence = viewModel::stopSequence,
                            onDeleteSchedule = viewModel::deleteSchedule,
                            onClearHistory = viewModel::clearHistory,
                            onSnackbarShown = viewModel::consumeSnackbar
                        )
                    }

                    composable(Routes.READINESS) {
                        val snapshot = dashboardState.readiness ?: ReadinessHelper.inspect(this@MainActivity)
                        ReadinessScreen(
                            snapshot = snapshot,
                            onRefresh = viewModel::refreshEnvironment,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.LOGS) {
                        ExecutionLogScreen(
                            attempts = attemptHistory,
                            traces = diagnosticLogs,
                            developerMode = settings.developerMode,
                            onCopyDiagnostics = viewModel::buildMaskedDiagnosticsText,
                            onClearLogs = viewModel::clearLogs,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            availableSims = dashboardState.availableSims,
                            readiness = dashboardState.readiness,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleAmoledBlack = viewModel::setAmoledBlack,
                            onToggleDynamicColor = viewModel::setDynamicColor,
                            onSelectDefaultCancelShield = viewModel::setDefaultCancelShieldSeconds,
                            onToggleDefaultChime = viewModel::setDefaultChimeEnabled,
                            onToggleDefaultSpeakerphone = viewModel::setDefaultSpeakerphoneEnabled,
                            onToggleDefaultStopIfAnswered = viewModel::setDefaultStopIfAnswered,
                            onSelectDefaultSim = viewModel::setDefaultSimSubscriptionId,
                            onChangeDefaultRepeats = viewModel::setDefaultTotalRepeats,
                            onChangeDefaultInterval = viewModel::setDefaultInterval,
                            onAddSnippet = viewModel::addCustomSnippet,
                            onUpdateSnippet = viewModel::updateCustomSnippet,
                            onRemoveSnippet = viewModel::removeCustomSnippet,
                            onToggleDeveloperMode = viewModel::setDeveloperMode,
                            onOpenReadiness = { navController.navigate(Routes.READINESS) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                val activeDraft = editorDraft
                if (activeDraft != null) {
                    ScheduleEditorSheet(
                        initialDraft = activeDraft,
                        editingSchedule = editingSchedule,
                        settings = settings,
                        availableSims = dashboardState.availableSims,
                        isSaving = isSaving,
                        onDismiss = {
                            editorDraft = null
                            editingSchedule = null
                        },
                        onResolveContactUri = { uri ->
                            viewModel.resolvePickedPhoneUri(this@MainActivity, uri)
                        },
                        onSaveSnippet = viewModel::addCustomSnippet,
                        onOpenReadiness = {
                            editorDraft = null
                            editingSchedule = null
                            navController.navigate(Routes.READINESS)
                        },
                        onSave = viewModel::saveDraft
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(PendingIntentFactory.EXTRA_OPEN_READINESS, false)) {
            openReadinessSignal = true
        }
    }
}
