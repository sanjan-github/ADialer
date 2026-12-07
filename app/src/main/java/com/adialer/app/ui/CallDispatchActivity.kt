package com.adialer.app.ui

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.adialer.app.ADialerApplication
import com.adialer.app.data.CallAttemptEntity
import com.adialer.app.data.ScheduleEntity
import com.adialer.app.domain.BusyLineDecision
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.PhoneValidator
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.scheduler.PendingIntentFactory
import com.adialer.app.telephony.PlaceCallResult
import com.adialer.app.ui.theme.ADialerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lockscreen-capable dispatch shield launched by AlarmManager.setAlarmClock() or Shade Call Now.
 * Enforces Back-press guard during countdown, same/cross-schedule collision rules in onNewIntent,
 * resize-safe SavedStateHandle shield timer, and explicit finish() on every terminal outcome.
 */
class CallDispatchActivity : ComponentActivity() {

    private val viewModel: CallDispatchViewModel by viewModels()

    private var activeSchedule by mutableStateOf<ScheduleEntity?>(null)
    private var activeAttempt by mutableStateOf<CallAttemptEntity?>(null)
    private var currentScheduleId: Long? = null
    private var remainingSecondsState by mutableIntStateOf(3)
    private var statusMessage by mutableStateOf("Preparing scheduled call...")
    private var isTerminalOrBusy by mutableStateOf(false)
    private var dialingInFlight = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableLockscreenWakeFlags()
        super.onCreate(savedInstanceState)
        val initialSettings = (application as ADialerApplication).container.settingsRepository.current
        val initialDark = when (initialSettings.themeMode) {
            com.adialer.app.data.ThemeMode.DARK -> true
            com.adialer.app.data.ThemeMode.LIGHT -> false
            com.adialer.app.data.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        enableEdgeToEdge(
            statusBarStyle = if (initialDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = if (initialDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        setContent {
            val appSettings by (application as ADialerApplication).container.settingsRepository.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (appSettings.themeMode) {
                com.adialer.app.data.ThemeMode.SYSTEM -> systemDark
                com.adialer.app.data.ThemeMode.LIGHT -> false
                com.adialer.app.data.ThemeMode.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (darkTheme) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                )
            }
            ADialerTheme(
                darkTheme = darkTheme,
                amoledBlack = appSettings.amoledBlack,
                dynamicColor = appSettings.dynamicColor
            ) {
                // Lock swipe-back while shield is active so PENDING attempt is never stranded without alarms
                BackHandler(enabled = !isTerminalOrBusy) {}
                CallDispatchScreen(
                    schedule = activeSchedule,
                    attempt = activeAttempt,
                    remainingSeconds = remainingSecondsState,
                    statusMessage = statusMessage,
                    isTerminalOrBusy = isTerminalOrBusy,
                    onCallNow = { triggerDialNow() },
                    onSkipThis = { skipCurrentAttempt() },
                    onStopSequence = { stopEntireSequence() }
                )
            }
        }

        handleIncomingIntent(intent, isNewIntent = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent, isNewIntent = true)
    }

    private fun enableLockscreenWakeFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleIncomingIntent(incoming: Intent?, isNewIntent: Boolean) {
        val scheduleId = incoming?.getLongExtra(PendingIntentFactory.EXTRA_SCHEDULE_ID, -1L) ?: -1L
        val attemptIdArg = incoming?.getLongExtra(PendingIntentFactory.EXTRA_ATTEMPT_ID, -1L) ?: -1L
        val skipShield = incoming?.getBooleanExtra(PendingIntentFactory.EXTRA_SKIP_SHIELD, false) ?: false

        if (scheduleId <= 0L) {
            finish()
            return
        }

        val app = applicationContext as ADialerApplication
        val container = app.container

        if (isNewIntent && currentScheduleId != null) {
            val currentId = currentScheduleId
            if (currentId == scheduleId) {
                if (skipShield && !dialingInFlight) {
                    triggerDialNow()
                }
                return
            } else {
                // Cross-schedule collision: defer incoming schedule safely by +30s
                lifecycleScope.launch {
                    val targetAttempt = if (attemptIdArg > 0L) {
                        container.database.callAttemptDao().getById(attemptIdArg)
                    } else {
                        container.database.callAttemptDao().getPendingForSchedule(scheduleId)
                    }
                    if (targetAttempt != null) {
                        container.scheduleEngine.deferBusyOrCollidingAttempt(
                            scheduleId = scheduleId,
                            attemptId = targetAttempt.id,
                            reason = "Deferred due to another active call shield"
                        )
                    }
                }
                return
            }
        }
        currentScheduleId = scheduleId

        // Cancel AlarmClock + +2s Watchdog + Watchdog FSI alert immediately
        container.alarmScheduler.cancelDispatchAndWatchdog(scheduleId)
        container.notificationHelper.cancelWatchdogFsiAlert(scheduleId)

        lifecycleScope.launch {
            val schedule = container.database.scheduleDao().getById(scheduleId)
            if (schedule == null || schedule.status != ScheduleStatus.ACTIVE) {
                finish()
                return@launch
            }
            val attempt = if (attemptIdArg > 0L) {
                container.database.callAttemptDao().getById(attemptIdArg)
            } else {
                container.database.callAttemptDao().getPendingForSchedule(scheduleId)
            }
            if (attempt == null || attempt.outcome != CallAttemptOutcome.PENDING) {
                finish()
                return@launch
            }

            if (!container.callPlacer.hasCallPermission()) {
                container.scheduleEngine.markPermissionNeeded(
                    scheduleId,
                    attempt.id,
                    "Make phone calls permission is required"
                )
                Toast.makeText(this@CallDispatchActivity, "Call permission required", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }

            if (container.callPlacer.isLineBusy()) {
                isTerminalOrBusy = true
                val decision = container.scheduleEngine.deferBusyOrCollidingAttempt(
                    scheduleId = scheduleId,
                    attemptId = attempt.id,
                    reason = "Phone already in a call"
                )
                statusMessage = when (decision) {
                    is BusyLineDecision.Defer -> "Phone busy - retrying shortly (${decision.nextDeferralCount}/5)"
                    BusyLineDecision.Exhausted -> "Phone remained busy - max deferrals reached"
                    null -> "Phone busy"
                }
                delay(1_200L)
                finish()
                return@launch
            }

            activeSchedule = schedule
            activeAttempt = attempt

            val shieldSeconds = if (skipShield) 0 else schedule.cancelShieldSeconds.coerceAtLeast(0)
            viewModel.initOrResetForAttempt(attempt.id, shieldSeconds)

            if (schedule.chimeEnabled && !viewModel.chimePlayed) {
                viewModel.chimePlayed = true
                container.preCallCuePlayer.playAlertCue()
            }

            if (shieldSeconds <= 0) {
                remainingSecondsState = 0
                triggerDialNow()
            } else {
                statusMessage = "Calling automatically when timer hits 0"
                runShieldCountdownLoop()
            }
        }
    }

    private fun runShieldCountdownLoop() {
        lifecycleScope.launch {
            while (!isTerminalOrBusy && !dialingInFlight) {
                val rem = viewModel.remainingSeconds()
                remainingSecondsState = rem
                if (rem <= 0) {
                    triggerDialNow()
                    break
                }
                delay(200L)
            }
        }
    }

    private fun triggerDialNow() {
        if (dialingInFlight || isTerminalOrBusy) return
        val schedule = activeSchedule ?: return
        val attempt = activeAttempt ?: return
        dialingInFlight = true
        isTerminalOrBusy = true
        statusMessage = "Dialing..."

        val container = (applicationContext as ADialerApplication).container
        lifecycleScope.launch {
            val claimed = container.scheduleEngine.claimForDialing(schedule.id, attempt.id)
            if (!claimed) {
                finish()
                return@launch
            }

            val contactLabel = schedule.contactName?.takeIf { it.isNotBlank() }
                ?: PhoneValidator.maskPhoneNumber(schedule.phoneNumberNormalized)
            val now = container.clock.nowMillis()

            val monitorStarted = container.callMonitorGateway.startMonitoring(
                scheduleId = schedule.id,
                attemptId = attempt.id,
                attemptNumber = attempt.attemptNumber,
                totalCalls = schedule.totalCalls,
                contactLabel = contactLabel,
                targetNumber = schedule.phoneNumberNormalized,
                placedAtMillis = now,
                speakerphoneEnabled = schedule.speakerphoneEnabled
            )
            if (!monitorStarted) {
                container.alarmScheduler.scheduleFallbackTimeout(
                    scheduleId = schedule.id,
                    attemptId = attempt.id,
                    attemptNumber = attempt.attemptNumber,
                    triggerAtMillis = now + 20_000L
                )
            }

            when (
                val placeResult = container.callPlacer.placeCall(
                    normalizedNumber = schedule.phoneNumberNormalized,
                    simSlotIndex = schedule.simSlotIndex,
                    subscriptionId = schedule.subscriptionId,
                    speakerphoneHint = schedule.speakerphoneEnabled
                )
            ) {
                is PlaceCallResult.Placed -> {
                    val modeTag = if (placeResult.usedFallbackIntent) "fallback dialer" else "system telecom"
                    container.scheduleEngine.logDiagnostic(
                        schedule.id,
                        attempt.attemptNumber,
                        "DIAL",
                        "Call placed via $modeTag"
                    )
                    finish()
                }

                is PlaceCallResult.PermissionDenied -> {
                    container.scheduleEngine.failDialingAttemptImmediately(
                        schedule.id,
                        attempt.id,
                        CallAttemptOutcome.FAILED_PERMISSION,
                        com.adialer.app.domain.OutcomeDisplayFormatter.sanitizeDiagnosticText(
                            "Missing ${placeResult.permission}"
                        )
                    )
                    finish()
                }

                is PlaceCallResult.Failed -> {
                    container.scheduleEngine.failDialingAttemptImmediately(
                        schedule.id,
                        attempt.id,
                        CallAttemptOutcome.FAILED_TELECOM,
                        placeResult.reason
                    )
                    Toast.makeText(this@CallDispatchActivity, placeResult.reason, Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }
    }

    private fun skipCurrentAttempt() {
        if (dialingInFlight || isTerminalOrBusy) return
        val schedule = activeSchedule ?: return
        val attempt = activeAttempt ?: return
        isTerminalOrBusy = true
        val container = (applicationContext as ADialerApplication).container
        lifecycleScope.launch {
            container.scheduleEngine.skipAttempt(schedule.id, attempt.id)
            finish()
        }
    }

    private fun stopEntireSequence() {
        if (dialingInFlight || isTerminalOrBusy) return
        val schedule = activeSchedule ?: return
        isTerminalOrBusy = true
        val container = (applicationContext as ADialerApplication).container
        lifecycleScope.launch {
            container.scheduleEngine.stopSequence(schedule.id, "Stopped from Call Shield")
            finish()
        }
    }
}

@Composable
private fun CallDispatchScreen(
    schedule: ScheduleEntity?,
    attempt: CallAttemptEntity?,
    remainingSeconds: Int,
    statusMessage: String,
    isTerminalOrBusy: Boolean,
    onCallNow: () -> Unit,
    onSkipThis: () -> Unit,
    onStopSequence: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SCHEDULED CALL",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = schedule?.contactName?.takeIf { it.isNotBlank() } ?: "Scheduled Number",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = schedule?.phoneNumberRaw ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (schedule != null && attempt != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        val simLabel = schedule.simSlotIndex?.let { "SIM ${it + 1}" } ?: "Default SIM"
                        Text(
                            text = "Attempt ${attempt.attemptNumber} of ${schedule.totalCalls}  •  $simLabel",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!isTerminalOrBusy && schedule != null) {
                    val total = schedule.cancelShieldSeconds.coerceAtLeast(1)
                    val progress = (remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(120.dp),
                        strokeWidth = 8.dp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "${remainingSeconds}s",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onCallNow,
                    enabled = !isTerminalOrBusy && schedule != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Call Now")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onSkipThis,
                        enabled = !isTerminalOrBusy && schedule != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Skip This")
                    }

                    FilledTonalButton(
                        onClick = onStopSequence,
                        enabled = !isTerminalOrBusy && schedule != null,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Stop All")
                    }
                }
            }
        }
    }
}
