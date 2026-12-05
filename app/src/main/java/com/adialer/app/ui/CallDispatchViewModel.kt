package com.adialer.app.ui

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel

/**
 * Holds resize-safe Cancel Shield state across foldables/orientation changes (API 36/37).
 */
class CallDispatchViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    var initializedForAttemptId: Long
        get() = savedStateHandle[KEY_ATTEMPT_ID] ?: -1L
        set(value) {
            savedStateHandle[KEY_ATTEMPT_ID] = value
        }

    var shieldDeadlineElapsedRealtimeMs: Long
        get() = savedStateHandle[KEY_DEADLINE_ELAPSED] ?: 0L
        set(value) {
            savedStateHandle[KEY_DEADLINE_ELAPSED] = value
        }

    var chimePlayed: Boolean
        get() = savedStateHandle[KEY_CHIME_PLAYED] ?: false
        set(value) {
            savedStateHandle[KEY_CHIME_PLAYED] = value
        }

    fun initOrResetForAttempt(attemptId: Long, shieldSeconds: Int) {
        if (initializedForAttemptId != attemptId) {
            initializedForAttemptId = attemptId
            chimePlayed = false
            shieldDeadlineElapsedRealtimeMs =
                if (shieldSeconds > 0) SystemClock.elapsedRealtime() + (shieldSeconds * 1_000L)
                else 0L
        }
    }

    fun remainingSeconds(): Int {
        val deadline = shieldDeadlineElapsedRealtimeMs
        if (deadline <= 0L) return 0
        val remainingMs = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        return ((remainingMs + 999L) / 1_000L).toInt()
    }

    companion object {
        private const val KEY_ATTEMPT_ID = "dispatch_attempt_id"
        private const val KEY_DEADLINE_ELAPSED = "dispatch_deadline_elapsed"
        private const val KEY_CHIME_PLAYED = "dispatch_chime_played"
    }
}
