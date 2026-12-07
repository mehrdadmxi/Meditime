package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FamilyProfileEntity::class,
        MedicineEntity::class,
        DoseRecordEntity::class,
        ReminderEventEntity::class,
    ],
    version = 1,
    exportSchema = false
)
abstract class MediTimeDatabase : RoomDatabase() {
    abstract fun mediTimeDao(): MediTimeDao

    companion object {
        @Volatile
        private var INSTANCE: MediTimeDatabase? = null

        fun getInstance(context: Context): MediTimeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MediTimeDatabase::class.java,
                    "meditime_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
