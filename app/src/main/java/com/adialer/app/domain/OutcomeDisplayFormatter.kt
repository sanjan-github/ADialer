package com.adialer.app.domain

object OutcomeDisplayFormatter {

    private val exactTokenMap: Map<String, String> = mapOf(
        "TIME_SET" to "System time changed",
        "TIMEZONE_CHANGED" to "Time zone changed",
        "BOOT_COMPLETED" to "Device booted",
        "LOCKED_BOOT_COMPLETED" to "Device started (locked)",
        "MY_PACKAGE_REPLACED" to "App updated",
        "SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" to "Exact alarm permission changed",
        "SEND_SMS" to "Send SMS permission",
        "CALL_PHONE" to "Make phone calls permission",
        "READ_PHONE_STATE" to "Phone status permission",
        "READ_CALL_LOG" to "Call log permission",
        "READ_CONTACTS" to "Contacts permission",
        "POST_NOTIFICATIONS" to "Notifications permission",
        "USE_FULL_SCREEN_INTENT" to "Lockscreen alert permission",
        "ANSWERED_LIKELY" to "Answered",
        "UNANSWERED_OR_BUSY" to "No answer",
        "UNKNOWN_CALL_LOG" to "Call ended (no answer data)",
        "SMS_SENT" to "Sent",
        "SMS_DELIVERED" to "Delivered",
        "CANCELLED_BY_USER" to "Cancelled by user",
        "FAILED_BUSY_LINE" to "Phone busy",
        "FAILED_TELECOM" to "Call failed",
        "FAILED_SMS" to "Message failed",
        "FAILED_PERMISSION" to "Permission required",
        "COMPLETED_ALL" to "Completed",
        "COMPLETED_ANSWERED" to "Answered — stopped",
        "ATTENTION_NEEDED" to "Needs attention",
        "ACTIVE" to "Active",
        "PAUSED" to "Paused",
        "CANCELLED" to "Cancelled"
    )

    private val screamingSnakeRegex = Regex("""\b[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+\b""")

    fun formatOutcomeLabel(
        outcome: CallAttemptOutcome,
        taskType: ScheduleType = ScheduleType.CALL
    ): String = when (outcome) {
        CallAttemptOutcome.PENDING -> "Pending"
        CallAttemptOutcome.DIALING -> "Dialing"
        CallAttemptOutcome.SENDING -> "Sending"
        CallAttemptOutcome.EVALUATING -> "Checking status"
        CallAttemptOutcome.ANSWERED_LIKELY -> "Answered"
        CallAttemptOutcome.UNANSWERED_OR_BUSY -> "No answer"
        CallAttemptOutcome.UNKNOWN_CALL_LOG -> "Call ended (no answer data)"
        CallAttemptOutcome.SMS_SENT -> "Sent"
        CallAttemptOutcome.SMS_DELIVERED -> "Delivered"
        CallAttemptOutcome.SKIPPED -> "Skipped"
        CallAttemptOutcome.CANCELLED_BY_USER ->
            if (taskType == ScheduleType.SMS) "Message cancelled" else "Cancelled by user"
        CallAttemptOutcome.FAILED_BUSY_LINE -> "Phone busy"
        CallAttemptOutcome.FAILED_TELECOM -> "Call failed"
        CallAttemptOutcome.FAILED_SMS -> "Message failed"
        CallAttemptOutcome.FAILED_PERMISSION ->
            if (taskType == ScheduleType.SMS) "SMS permission required" else "Permission required"
    }

    fun formatScheduleStatusLabel(
        status: ScheduleStatus,
        taskType: ScheduleType = ScheduleType.CALL
    ): String = when (status) {
        ScheduleStatus.ACTIVE -> "Active"
        ScheduleStatus.PAUSED -> "Paused"
        ScheduleStatus.COMPLETED_ALL ->
            if (taskType == ScheduleType.SMS) "Messages sent" else "Completed"
        ScheduleStatus.COMPLETED_ANSWERED -> "Answered — stopped"
        ScheduleStatus.CANCELLED -> "Cancelled"
        ScheduleStatus.ATTENTION_NEEDED -> "Needs attention"
    }

    fun formatCategoryLabel(category: String): String = when (category.uppercase()) {
        "SCHEDULER" -> "Scheduler"
        "SMS" -> "Messaging"
        "CALL_PLACE", "TELECOM" -> "Calling"
        "CALL_MONITOR" -> "Call monitor"
        "BOOT", "SYSTEM" -> "System"
        "WATCHDOG" -> "Watchdog"
        "SHADE" -> "Notification"
        "SETTINGS" -> "Settings"
        else -> formatSnakeToken(category)
    }

    fun sanitizeDiagnosticText(raw: String): String {
        if (raw.isEmpty()) return raw
        var cleaned = raw
            .replace("android.intent.action.", "")
            .replace("android.app.action.", "")
            .replace("android.permission.", "")
        cleaned = screamingSnakeRegex.replace(cleaned) { match ->
            exactTokenMap[match.value] ?: formatSnakeToken(match.value)
        }
        return cleaned
    }

    private fun formatSnakeToken(token: String): String {
        val words = token.split('_')
            .filter { it.isNotBlank() }
            .map { it.lowercase() }
        if (words.isEmpty()) return token
        return words.joinToString(" ").replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase() else ch.toString()
        }
    }
}
