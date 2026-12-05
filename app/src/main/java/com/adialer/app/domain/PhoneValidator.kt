package com.adialer.app.domain

fun interface EmergencyNumberChecker {
    fun isEmergencyNumber(number: String): Boolean
}

data class ValidatedPhone(
    val raw: String,
    val normalized: String,
    val masked: String
)

sealed interface PhoneValidationResult {
    data class Valid(val phone: ValidatedPhone) : PhoneValidationResult
    data class Invalid(val reason: String) : PhoneValidationResult
}

object PhoneValidator {

    private val COMMON_EMERGENCY_NUMBERS = setOf(
        "911", "112", "999", "100", "101", "102", "108", "000", "110", "119", "118"
    )

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length)
        for (i in trimmed.indices) {
            val ch = trimmed[i]
            if (ch == '+' && sb.isEmpty()) {
                sb.append(ch)
            } else if (ch.isDigit()) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun maskPhoneNumber(number: String): String {
        val normalized = normalize(number)
        if (normalized.length <= 4) {
            return if (normalized.isEmpty()) "(empty)" else "••••"
        }
        val tail = normalized.takeLast(4)
        val prefix = if (normalized.startsWith("+") && normalized.length > 7) {
            normalized.take(3) + " "
        } else {
            ""
        }
        val bulletCount = (normalized.length - tail.length - prefix.trim().length).coerceIn(2, 6)
        return prefix + "•".repeat(bulletCount) + tail
    }

    fun validate(
        raw: String,
        emergencyChecker: EmergencyNumberChecker
    ): PhoneValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return PhoneValidationResult.Invalid("Enter a phone number or pick a contact")
        }
        if (trimmed.any { it.isLetter() }) {
            return PhoneValidationResult.Invalid("Phone number cannot contain letters")
        }
        val normalized = normalize(trimmed)
        val digitsOnly = normalized.removePrefix("+")
        if (digitsOnly.length < 3) {
            return PhoneValidationResult.Invalid("Phone number must be at least 3 digits")
        }
        if (digitsOnly.length > 20) {
            return PhoneValidationResult.Invalid("Phone number is too long (max 20 digits)")
        }
        if (digitsOnly in COMMON_EMERGENCY_NUMBERS ||
            emergencyChecker.isEmergencyNumber(normalized) ||
            emergencyChecker.isEmergencyNumber(digitsOnly)
        ) {
            return PhoneValidationResult.Invalid("Emergency numbers cannot be scheduled")
        }
        return PhoneValidationResult.Valid(
            ValidatedPhone(
                raw = trimmed,
                normalized = normalized,
                masked = maskPhoneNumber(normalized)
            )
        )
    }
}
