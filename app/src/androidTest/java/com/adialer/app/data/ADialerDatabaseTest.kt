package com.adialer.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.adialer.app.domain.CallAttemptOutcome
import com.adialer.app.domain.ScheduleStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ADialerDatabaseTest {

    private lateinit var db: ADialerDatabase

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
}
