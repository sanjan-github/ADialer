package com.adialer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSegmentCalculatorTest {

    @Test
    fun `empty and single GSM-7 boundary calculate 160 septets`() {
        val empty = SmsSegmentCalculator.analyze("")
        assertEquals(0, empty.segmentCount)
        assertEquals(160, empty.remainingInCurrentSegment)
        assertFalse(empty.isUnicode)

        val exact160 = SmsSegmentCalculator.analyze("a".repeat(160))
        assertEquals(1, exact160.segmentCount)
        assertEquals(0, exact160.remainingInCurrentSegment)
        assertFalse(exact160.isUnicode)

        val wrapped161 = SmsSegmentCalculator.analyze("a".repeat(161))
        assertEquals(2, wrapped161.segmentCount)
        assertEquals(153 * 2 - 161, wrapped161.remainingInCurrentSegment)
        assertFalse(wrapped161.isUnicode)
    }

    @Test
    fun `GSM extension characters count as two septets without triggering Unicode`() {
        val text = "Budget: €100 [ok]"
        val info = SmsSegmentCalculator.analyze(text)
        assertFalse(info.isUnicode)
        // '€', '[', ']' each consume 2 septets -> +3 extra septets over 17 chars = 20 septets
        assertEquals(text.length, info.characterCount)
        assertEquals(20, info.unitCount)
        assertEquals(1, info.segmentCount)

        val boundary80Euro = SmsSegmentCalculator.analyze("€".repeat(80))
        assertFalse(boundary80Euro.isUnicode)
        assertEquals(160, boundary80Euro.unitCount)
        assertEquals(1, boundary80Euro.segmentCount)

        val over81Euro = SmsSegmentCalculator.analyze("€".repeat(81))
        assertFalse(over81Euro.isUnicode)
        assertEquals(162, over81Euro.unitCount)
        assertEquals(2, over81Euro.segmentCount)
    }

    @Test
    fun `unicode and emojis switch cleanly to 70 and 67 boundaries`() {
        val emoji = SmsSegmentCalculator.analyze("Hello 😊")
        assertTrue(emoji.isUnicode)
        assertEquals(1, emoji.segmentCount)
        assertEquals(70 - "Hello 😊".length, emoji.remainingInCurrentSegment)

        val exact70 = SmsSegmentCalculator.analyze("नमस्ते".repeat(11) + "abcd")
        assertEquals(70, exact70.unitCount)
        assertEquals(1, exact70.segmentCount)
        assertEquals(0, exact70.remainingInCurrentSegment)

        val over71 = SmsSegmentCalculator.analyze("α".repeat(71))
        assertTrue(over71.isUnicode)
        assertEquals(2, over71.segmentCount)
        assertEquals(67 * 2 - 71, over71.remainingInCurrentSegment)
    }
}
