package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OutcomeDisplayFormatterTest {

    @Test
    fun `formats all CallAttemptOutcome values cleanly without underscores`() {
        ScheduleType.entries.forEach { taskType ->
            CallAttemptOutcome.entries.forEach { outcome ->
                val label = OutcomeDisplayFormatter.formatOutcomeLabel(outcome, taskType)
                assertFalse("Outcome label contained underscore: $label", label.contains('_'))
                assertFalse("Outcome label was empty for $outcome", label.isBlank())
            }
        }
        assertEquals("Sent", OutcomeDisplayFormatter.formatOutcomeLabel(CallAttemptOutcome.SMS_SENT, ScheduleType.SMS))
        assertEquals("Delivered", OutcomeDisplayFormatter.formatOutcomeLabel(CallAttemptOutcome.SMS_DELIVERED, ScheduleType.SMS))
        assertEquals("Answered", OutcomeDisplayFormatter.formatOutcomeLabel(CallAttemptOutcome.ANSWERED_LIKELY, ScheduleType.CALL))
        assertEquals("No answer", OutcomeDisplayFormatter.formatOutcomeLabel(CallAttemptOutcome.UNANSWERED_OR_BUSY, ScheduleType.CALL))
    }

    @Test
    fun `formats all ScheduleStatus values and categories cleanly without underscores`() {
        ScheduleType.entries.forEach { taskType ->
            ScheduleStatus.entries.forEach { status ->
                val label = OutcomeDisplayFormatter.formatScheduleStatusLabel(status, taskType)
                assertFalse("Status label contained underscore: $label", label.contains('_'))
            }
        }
        assertEquals("Calling", OutcomeDisplayFormatter.formatCategoryLabel("CALL_PLACE"))
        assertEquals("Messaging", OutcomeDisplayFormatter.formatCategoryLabel("SMS"))
        assertEquals("Call monitor", OutcomeDisplayFormatter.formatCategoryLabel("CALL_MONITOR"))
    }

    @Test
    fun `sanitizes android intent actions, permissions, and screaming snake tokens`() {
        assertEquals(
            "Rehydrated after System time changed",
            OutcomeDisplayFormatter.sanitizeDiagnosticText("Rehydrated after android.intent.action.TIME_SET")
        )
        assertEquals(
            "Rehydrated after Device booted",
            OutcomeDisplayFormatter.sanitizeDiagnosticText("Rehydrated after android.intent.action.BOOT_COMPLETED")
        )
        assertEquals(
            "Missing Send SMS permission",
            OutcomeDisplayFormatter.sanitizeDiagnosticText("Missing android.permission.SEND_SMS")
        )
        assertEquals(
            "Attempt ended with Answered",
            OutcomeDisplayFormatter.sanitizeDiagnosticText("Attempt ended with ANSWERED_LIKELY")
        )
        assertEquals(
            "Stopped because Completed",
            OutcomeDisplayFormatter.sanitizeDiagnosticText("Stopped because COMPLETED_ALL")
        )
        val fallback = OutcomeDisplayFormatter.sanitizeDiagnosticText("Unexpected CUSTOM_CARRIER_ERROR occurred")
        assertFalse(fallback.contains('_'))
        assertEquals("Unexpected Custom carrier error occurred", fallback)
    }
}
