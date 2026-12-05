package com.adialer.app.scheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndRequestCodeTest {

    @Test
    fun `request codes never collide across schedule kinds`() {
        val codesForSchedule1 = listOf(
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_ALARM_CLOCK),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_WATCHDOG),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_SHOW_MAIN),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_SHADE_CALL_NOW),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_SHADE_SKIP),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_SHADE_STOP),
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_FALLBACK_TIMEOUT)
        )
        assertEquals(codesForSchedule1.size, codesForSchedule1.toSet().size)
        assertNotEquals(
            PendingIntentFactory.requestCode(1L, PendingIntentFactory.KIND_ALARM_CLOCK),
            PendingIntentFactory.requestCode(2L, PendingIntentFactory.KIND_ALARM_CLOCK)
        )
    }

    @Test
    fun `notification ids stay cleanly partitioned from FGS id`() {
        val sid = 42L
        val countdownId = NotificationHelper.countdownNotificationId(sid)
        val watchdogId = NotificationHelper.watchdogNotificationId(sid)
        val alertId = NotificationHelper.alertNotificationId(sid)
        val fgsId = NotificationHelper.MONITOR_FGS_NOTIFICATION_ID

        val all = setOf(countdownId, watchdogId, alertId, fgsId)
        assertEquals(4, all.size)
        assertTrue(countdownId in 1 until fgsId)
    }
}
