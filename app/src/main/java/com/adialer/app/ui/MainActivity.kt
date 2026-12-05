package com.adialer.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.scheduler.PendingIntentFactory
import com.adialer.app.ui.theme.ADialerTheme

private object Routes {
    const val SCHEDULES = "schedules"
    const val READINESS = "readiness"
    const val LOGS = "logs"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var openReadinessSignal by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startInReadiness = intent?.getBooleanExtra(PendingIntentFactory.EXTRA_OPEN_READINESS, false) == true

        setContent {
            ADialerTheme {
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

                val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
                val attemptHistory by viewModel.attemptHistory.collectAsStateWithLifecycle()
                val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
                val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

                var showEditorSheet by remember { mutableStateOf(false) }
                var editingSchedule by remember { mutableStateOf<ScheduleEntity?>(null) }
                var initialTestIn10s by remember { mutableStateOf(false) }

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
                            onNewSchedule = { testIn10s ->
                                editingSchedule = null
                                initialTestIn10s = testIn10s
                                viewModel.refreshEnvironment()
                                showEditorSheet = true
                            },
                            onEditSchedule = { item ->
                                editingSchedule = item.schedule
                                initialTestIn10s = false
                                viewModel.refreshEnvironment()
                                showEditorSheet = true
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
                            onCopyDiagnostics = viewModel::buildMaskedDiagnosticsText,
                            onClearLogs = viewModel::clearLogs,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (showEditorSheet) {
                    ScheduleEditorSheet(
                        editingSchedule = editingSchedule,
                        initialTestIn10s = initialTestIn10s,
                        availableSims = dashboardState.availableSims,
                        isSaving = isSaving,
                        onDismiss = { showEditorSheet = false },
                        onResolveContactUri = { uri ->
                            viewModel.resolvePickedPhoneUri(this@MainActivity, uri)
                        },
                        onSave = viewModel::saveSchedule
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
