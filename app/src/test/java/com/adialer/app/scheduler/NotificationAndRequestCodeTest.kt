package com.adialer.app.scheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndRequestCodeTest {

    @Test
    fun `PendingIntentFactory schedule request codes are disjoint across schedules and kinds`() {
        val kinds = listOf(
            PendingIntentFactory.KIND_ALARM_CLOCK,
            PendingIntentFactory.KIND_WATCHDOG,
            PendingIntentFactory.KIND_SHOW_MAIN,
            PendingIntentFactory.KIND_SHADE_CALL_NOW,
            PendingIntentFactory.KIND_SHADE_SKIP,
            PendingIntentFactory.KIND_SHADE_STOP,
            PendingIntentFactory.KIND_FALLBACK_TIMEOUT,
            PendingIntentFactory.KIND_SMS_DISPATCH,
            PendingIntentFactory.KIND_SHADE_SEND_NOW
        )
        val seen = hashSetOf<Int>()
        for (scheduleId in 1L..500L) {
            for (kind in kinds) {
                val code = PendingIntentFactory.requestCode(scheduleId, kind)
                assertTrue("Expected positive code, got $code", code > 0)
                assertTrue("Duplicate request code $code for s=$scheduleId k=$kind", seen.add(code))
            }
        }
    }

    @Test
    fun `SMS receipt request codes are strictly negative and disjoint across attempts, parts, and direction`() {
        val scheduleCodes = (1L..50L).flatMap { s ->
            (1..9).map { k -> PendingIntentFactory.requestCode(s, k) }
        }.toSet()

        val receiptCodes = hashSetOf<Int>()
        for (attemptId in 1L..200L) {
            for (partIndex in 0..9) {
                val sent = PendingIntentFactory.smsReceiptRequestCode(attemptId, partIndex, isDelivery = false)
                val delivered = PendingIntentFactory.smsReceiptRequestCode(attemptId, partIndex, isDelivery = true)
                assertTrue("Expected negative receipt code <= -1000, got $sent", sent <= -1000)
                assertTrue("Expected negative receipt code <= -1000, got $delivered", delivered <= -1000)
                assertTrue(sent !in scheduleCodes)
                assertTrue(delivered !in scheduleCodes)
                assertTrue("Duplicate sent code $sent", receiptCodes.add(sent))
                assertTrue("Duplicate delivered code $delivered", receiptCodes.add(delivered))
            }
        }
        assertEquals(200 * 10 * 2, receiptCodes.size)
    }

    @Test
    fun `NotificationHelper partitions notification IDs across countdown, watchdog, alert, sms result, and FGS`() {
        val ids = hashSetOf(NotificationHelper.MONITOR_FGS_NOTIFICATION_ID)
        for (scheduleId in 1L..200L) {
            assertTrue(ids.add(NotificationHelper.countdownNotificationId(scheduleId)))
            assertTrue(ids.add(NotificationHelper.watchdogNotificationId(scheduleId)))
            assertTrue(ids.add(NotificationHelper.alertNotificationId(scheduleId)))
            assertTrue(ids.add(NotificationHelper.smsResultNotificationId(scheduleId)))
        }
    }
}
