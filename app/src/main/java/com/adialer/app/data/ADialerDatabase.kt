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
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ADialerDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun callAttemptDao(): CallAttemptDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao

    companion object {
        fun build(context: Context): ADialerDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ADialerDatabase::class.java,
                "adialer.db"
            ).build()
    }
}
