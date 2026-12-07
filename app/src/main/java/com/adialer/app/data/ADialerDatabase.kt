package com.adialer.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ScheduleEntity::class,
        CallAttemptEntity::class,
        DiagnosticLogEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ADialerDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun callAttemptDao(): CallAttemptDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao

    companion object {
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE schedules ADD COLUMN taskType TEXT NOT NULL DEFAULT 'CALL'")
                db.execSQL("ALTER TABLE schedules ADD COLUMN messageBody TEXT")
                db.execSQL("ALTER TABLE schedules ADD COLUMN isTest INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_schedules_isTest ON schedules(isTest)")
                db.execSQL("ALTER TABLE call_attempts ADD COLUMN smsPartCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE call_attempts ADD COLUMN smsSentState TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE call_attempts ADD COLUMN smsDeliveredState TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE call_attempts ADD COLUMN smsSentAtMillis INTEGER")
                db.execSQL("ALTER TABLE call_attempts ADD COLUMN smsDeliveredAtMillis INTEGER")
            }
        }

        fun build(context: Context): ADialerDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ADialerDatabase::class.java,
                "adialer.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
