package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneValidatorTest {

    private val noEmergency = EmergencyNumberChecker { false }

    @Test
    fun `validates and normalizes formatted international number`() {
        val result = PhoneValidator.validate(" +91 (987) 654-3210 ", noEmergency)
        assertTrue(result is PhoneValidationResult.Valid)
        val valid = (result as PhoneValidationResult.Valid).phone
        assertEquals("+919876543210", valid.normalized)
        assertEquals("+91 ••••••3210", valid.masked)
    }

    @Test
    fun `validates short 3-digit internal extension`() {
        val result = PhoneValidator.validate("123", noEmergency)
        assertTrue(result is PhoneValidationResult.Valid)
        val valid = (result as PhoneValidationResult.Valid).phone
        assertEquals("123", valid.normalized)
        assertEquals("••••", valid.masked)
    }

    @Test
    fun `rejects empty letters and too-short numbers`() {
        assertTrue(PhoneValidator.validate("   ", noEmergency) is PhoneValidationResult.Invalid)
        assertTrue(PhoneValidator.validate("123-CALL", noEmergency) is PhoneValidationResult.Invalid)
        assertTrue(PhoneValidator.validate("12", noEmergency) is PhoneValidationResult.Invalid)
        assertTrue(
            PhoneValidator.validate("123456789012345678901", noEmergency) is PhoneValidationResult.Invalid
        )
    }

    @Test
    fun `rejects built-in emergency numbers and injected checker emergency numbers`() {
        assertTrue(PhoneValidator.validate("911", noEmergency) is PhoneValidationResult.Invalid)
        assertTrue(PhoneValidator.validate("112", noEmergency) is PhoneValidationResult.Invalid)
        assertTrue(PhoneValidator.validate("999", noEmergency) is PhoneValidationResult.Invalid)

        val customEmergency = EmergencyNumberChecker { it == "+18009110000" }
        assertTrue(
            PhoneValidator.validate("+1 800-911-0000", customEmergency) is PhoneValidationResult.Invalid
        )
    }
}
