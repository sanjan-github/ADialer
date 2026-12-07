package com.adialer.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.ScheduleStatus
import com.adialer.app.domain.ScheduleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ADialerDatabaseTest {

    private lateinit var db: ADialerDatabase

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ADialerDatabase::class.java
    )

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ADialerDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun atomicClaimsEnforceSingleWinnerAndDiagnosticCap() = runBlocking {
        val schId = db.scheduleDao().insert(
            ScheduleEntity(
                contactName = "Test",
                phoneNumberRaw = "+15551234567",
                phoneNumberNormalized = "+15551234567",
                startAtMillis = 1000L,
                nextTriggerAtMillis = 1000L,
                zoneId = "UTC",
                totalCalls = 2,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                createdAtMillis = 500L,
                updatedAtMillis = 500L
            )
        )
        val attId = db.callAttemptDao().insert(
            CallAttemptEntity(
                scheduleId = schId,
                attemptNumber = 1,
                scheduledAtMillis = 1000L,
                outcome = CallAttemptOutcome.PENDING
            )
        )

        assertEquals(1, db.callAttemptDao().claimForDialing(attId, 1000L, 1000L))
        assertEquals(0, db.callAttemptDao().claimForDialing(attId, 1001L, 1001L))
        assertEquals(1, db.callAttemptDao().claimForEvaluation(attId))
        assertEquals(0, db.callAttemptDao().claimForEvaluation(attId))
        assertEquals(
            1,
            db.callAttemptDao().finishEvaluation(
                attemptId = attId,
                outcome = CallAttemptOutcome.UNANSWERED_OR_BUSY,
                endedAtMillis = 2000L,
                durationSeconds = 0L,
                matchedCallLogId = 77L,
                errorDetail = null
            )
        )
        assertEquals(listOf(77L), db.callAttemptDao().getMatchedCallLogIds())
        assertEquals(ScheduleStatus.ACTIVE, db.scheduleDao().getById(schId)?.status)
    }

    @Test
    fun migrate1To2PreservesExistingRowsAndAppliesDefaults() {
        val dbName = "migration-v1-to-v2-test"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase(dbName)

        migrationHelper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO schedules (
                    id, contactName, phoneNumberRaw, phoneNumberNormalized,
                    startAtMillis, nextTriggerAtMillis, zoneId, totalCalls,
                    completedCalls, intervalMillis, stopIfAnswered,
                    simSlotIndex, subscriptionId, chimeEnabled, speakerphoneEnabled,
                    cancelShieldSeconds, status, lastError, createdAtMillis, updatedAtMillis
                ) VALUES (
                    10, 'Mom', '+919999999999', '+919999999999',
                    10000, 10000, 'Asia/Kolkata', 3,
                    1, 60000, 1,
                    0, 1, 1, 0,
                    3, 'ACTIVE', NULL, 5000, 9000
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO call_attempts (
                    id, scheduleId, attemptNumber, scheduledAtMillis,
                    triggeredAtMillis, placedAtMillis, endedAtMillis, durationSeconds,
                    matchedCallLogId, busyDeferralCount, outcome, errorDetail
                ) VALUES (
                    20, 10, 1, 10000,
                    10001, 10005, 10025, 20,
                    501, 0, 'ANSWERED_LIKELY', NULL
                )
                """.trimIndent()
            )
            close()
        }

        val migratedDb = migrationHelper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            ADialerDatabase.MIGRATION_1_2
        )

        migratedDb.query("SELECT taskType, messageBody, isTest FROM schedules WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("CALL", c.getString(0))
            assertTrue(c.isNull(1))
            assertEquals(0, c.getInt(2))
        }
        migratedDb.query("SELECT smsPartCount, smsSentState, smsDeliveredState, outcome FROM call_attempts WHERE id = 20").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
            assertEquals("", c.getString(1))
            assertEquals("", c.getString(2))
            assertEquals("ANSWERED_LIKELY", c.getString(3))
        }
        migratedDb.close()

        val roomDb = Room.databaseBuilder(context, ADialerDatabase::class.java, dbName)
            .addMigrations(ADialerDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val restored = roomDb.scheduleDao().getById(10L)!!
                assertEquals(ScheduleType.CALL, restored.taskType)
                assertNull(restored.messageBody)
                assertFalse(restored.isTest)
                assertEquals("Mom", restored.contactName)
            }
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun observeAllWithAttemptsSortsActiveAscHistoryDescAndFiltersIsTest() = runBlocking {
        fun sampleSchedule(
            contact: String,
            status: ScheduleStatus,
            nextTrigger: Long?,
            updated: Long,
            isTest: Boolean = false
        ) = ScheduleEntity(
            contactName = contact,
            phoneNumberRaw = "+15550000001",
            phoneNumberNormalized = "+15550000001",
            startAtMillis = 1000L,
            nextTriggerAtMillis = nextTrigger,
            zoneId = "UTC",
            totalCalls = 2,
            intervalMillis = 60_000L,
            stopIfAnswered = true,
            isTest = isTest,
            status = status,
            createdAtMillis = 100L,
            updatedAtMillis = updated
        )

        db.scheduleDao().insert(sampleSchedule("Active-Late", ScheduleStatus.ACTIVE, 3000L, 500L))
        db.scheduleDao().insert(sampleSchedule("Active-Soon", ScheduleStatus.ACTIVE, 1000L, 400L))
        db.scheduleDao().insert(sampleSchedule("Active-Test", ScheduleStatus.ACTIVE, 2000L, 450L, isTest = true))
        db.scheduleDao().insert(sampleSchedule("Done-Old", ScheduleStatus.COMPLETED_ALL, null, 200L))
        db.scheduleDao().insert(sampleSchedule("Done-New", ScheduleStatus.CANCELLED, null, 900L))
        db.scheduleDao().insert(sampleSchedule("Done-Mid", ScheduleStatus.COMPLETED_ANSWERED, null, 500L))
        db.scheduleDao().insert(sampleSchedule("Done-Test", ScheduleStatus.COMPLETED_ALL, null, 999L, isTest = true))

        val normalOrder = db.scheduleDao().observeAllWithAttempts(includeTests = false).first()
            .map { it.schedule.contactName }
        assertEquals(
            listOf("Active-Soon", "Active-Test", "Active-Late", "Done-New", "Done-Mid", "Done-Old"),
            normalOrder
        )

        val devOrder = db.scheduleDao().observeAllWithAttempts(includeTests = true).first()
            .map { it.schedule.contactName }
        assertEquals(
            listOf("Active-Soon", "Active-Test", "Active-Late", "Done-Test", "Done-New", "Done-Mid", "Done-Old"),
            devOrder
        )
    }

    @Test
    fun smsAttemptClaimsPartUpdatesUpgradeAndHistoryFiltering() = runBlocking {
        val normalSch = db.scheduleDao().insert(
            ScheduleEntity(
                taskType = ScheduleType.SMS,
                contactName = "Alice",
                phoneNumberRaw = "+15551112222",
                phoneNumberNormalized = "+15551112222",
                messageBody = "Hello",
                startAtMillis = 1000L,
                nextTriggerAtMillis = 1000L,
                zoneId = "UTC",
                totalCalls = 1,
                intervalMillis = 60_000L,
                stopIfAnswered = false,
                isTest = false,
                createdAtMillis = 500L,
                updatedAtMillis = 500L
            )
        )
        val testSch = db.scheduleDao().insert(
            ScheduleEntity(
                taskType = ScheduleType.CALL,
                contactName = "Quick Test",
                phoneNumberRaw = "+15553334444",
                phoneNumberNormalized = "+15553334444",
                startAtMillis = 1000L,
                nextTriggerAtMillis = 1000L,
                zoneId = "UTC",
                totalCalls = 1,
                intervalMillis = 60_000L,
                stopIfAnswered = true,
                isTest = true,
                createdAtMillis = 600L,
                updatedAtMillis = 600L
            )
        )

        val smsAttempt = db.callAttemptDao().insert(
            CallAttemptEntity(
                scheduleId = normalSch,
                attemptNumber = 1,
                scheduledAtMillis = 1000L
            )
        )
        db.callAttemptDao().insert(
            CallAttemptEntity(
                scheduleId = testSch,
                attemptNumber = 1,
                scheduledAtMillis = 1000L,
                outcome = CallAttemptOutcome.ANSWERED_LIKELY
            )
        )

        assertEquals(1, db.callAttemptDao().claimForSending(smsAttempt, 1100L, 2, "PP"))
        assertTrue(db.callAttemptDao().hasInFlightAttempt(normalSch))
        assertEquals(1, db.callAttemptDao().getOrphanedInFlightAttempts().size)

        assertEquals(
            1,
            db.callAttemptDao().updateSmsPartStates(smsAttempt, "SS", "PP", 1200L, null)
        )
        assertEquals(1, db.callAttemptDao().claimForEvaluation(smsAttempt))
        assertEquals(
            1,
            db.callAttemptDao().finishEvaluation(
                attemptId = smsAttempt,
                outcome = CallAttemptOutcome.SMS_SENT,
                endedAtMillis = 1200L,
                durationSeconds = null,
                matchedCallLogId = null,
                errorDetail = null
            )
        )
        assertFalse(db.callAttemptDao().hasInFlightAttempt(normalSch))

        assertEquals(1, db.callAttemptDao().upgradeSmsToDelivered(smsAttempt, "DD", 1500L))
        assertEquals(CallAttemptOutcome.SMS_DELIVERED, db.callAttemptDao().getById(smsAttempt)?.outcome)

        val userHistory = db.callAttemptDao().observeHistoryRows(includeTests = false).first()
        assertEquals(1, userHistory.size)
        assertEquals(ScheduleType.SMS, userHistory.first().taskType)

        val devHistory = db.callAttemptDao().observeHistoryRows(includeTests = true).first()
        assertEquals(2, devHistory.size)
    }
}
