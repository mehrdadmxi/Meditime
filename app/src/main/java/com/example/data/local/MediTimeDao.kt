package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediTimeDao {

    // Family Profiles
    @Query("SELECT * FROM family_profiles ORDER BY createdAt ASC")
    fun observeAllProfiles(): Flow<List<FamilyProfileEntity>>

    @Query("SELECT * FROM family_profiles ORDER BY createdAt ASC")
    suspend fun getAllProfilesOnce(): List<FamilyProfileEntity>

    @Query("SELECT * FROM family_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): FamilyProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: FamilyProfileEntity)

    @Query("DELETE FROM family_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: String)

    @Query("UPDATE family_profiles SET isSynced = :synced")
    suspend fun markAllProfilesSynced(synced: Boolean)

    // Medicines
    @Query("SELECT * FROM medicines ORDER BY createdAt DESC")
    fun observeAllMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE profileId = :profileId ORDER BY isActive DESC, name ASC")
    fun observeMedicinesForProfile(profileId: String): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE profileId = :profileId")
    suspend fun getMedicinesForProfileOnce(profileId: String): List<MedicineEntity>

    @Query("SELECT * FROM medicines")
    suspend fun getAllMedicinesOnce(): List<MedicineEntity>

    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    suspend fun getMedicineById(id: String): MedicineEntity?

    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    fun observeMedicineById(id: String): Flow<MedicineEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedicine(medicine: MedicineEntity)

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun deleteMedicineById(id: String)

    @Query("DELETE FROM medicines WHERE profileId = :profileId")
    suspend fun deleteMedicinesForProfile(profileId: String)

    @Query("DELETE FROM medicines WHERE isDemo = 1")
    suspend fun deleteDemoMedicines()

    // Dose Records
    @Query("SELECT * FROM dose_records WHERE profileId = :profileId AND scheduledDateEpochDay = :epochDay ORDER BY scheduledTime ASC")
    fun observeDosesForProfileOnDate(profileId: String, epochDay: Long): Flow<List<DoseRecordEntity>>

    @Query("SELECT * FROM dose_records WHERE scheduledDateEpochDay = :epochDay ORDER BY scheduledTime ASC")
    fun observeAllDosesOnDate(epochDay: Long): Flow<List<DoseRecordEntity>>

    @Query("SELECT * FROM dose_records WHERE profileId = :profileId AND scheduledDateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY scheduledDateEpochDay DESC, scheduledTime ASC")
    fun observeDosesInRange(profileId: String, startEpochDay: Long, endEpochDay: Long): Flow<List<DoseRecordEntity>>

    @Query("SELECT * FROM dose_records WHERE medicineId = :medicineId ORDER BY scheduledDateEpochDay DESC, scheduledTime DESC LIMIT 40")
    fun observeDosesForMedicine(medicineId: String): Flow<List<DoseRecordEntity>>

    @Query("SELECT * FROM dose_records WHERE id = :id LIMIT 1")
    suspend fun getDoseById(id: String): DoseRecordEntity?

    @Query("SELECT * FROM dose_records WHERE id = :id LIMIT 1")
    fun observeDoseById(id: String): Flow<DoseRecordEntity?>

    @Query("SELECT * FROM dose_records WHERE medicineId = :medicineId AND profileId = :profileId AND scheduledDateEpochDay = :epochDay AND scheduledTime = :time LIMIT 1")
    suspend fun findDoseByKey(medicineId: String, profileId: String, epochDay: Long, time: String): DoseRecordEntity?

    @Query("SELECT * FROM dose_records WHERE status IN ('UPCOMING', 'DUE_NOW', 'SNOOZED') ORDER BY scheduledAtMillis ASC")
    suspend fun getPendingDosesOnce(): List<DoseRecordEntity>

    @Query("SELECT * FROM dose_records")
    suspend fun getAllDosesOnce(): List<DoseRecordEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDoseIgnoreDuplicate(dose: DoseRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDose(dose: DoseRecordEntity)

    @Query("DELETE FROM dose_records WHERE medicineId = :medicineId AND status IN ('UPCOMING', 'DUE_NOW', 'SNOOZED') AND scheduledDateEpochDay >= :fromEpochDay")
    suspend fun deleteFuturePendingDosesForMedicine(medicineId: String, fromEpochDay: Long)

    @Query("DELETE FROM dose_records WHERE medicineId = :medicineId")
    suspend fun deleteDosesForMedicine(medicineId: String)

    @Query("DELETE FROM dose_records WHERE profileId = :profileId")
    suspend fun deleteDosesForProfile(profileId: String)

    @Query("DELETE FROM dose_records WHERE isDemo = 1")
    suspend fun deleteDemoDoses()

    // Reminder Events & Caregiver Alerts
    @Query("SELECT * FROM reminder_events ORDER BY createdAt DESC LIMIT 100")
    fun observeRecentEvents(): Flow<List<ReminderEventEntity>>

    @Query("SELECT * FROM reminder_events WHERE status = 'OVERDUE_CAREGIVER_ALERT' ORDER BY createdAt DESC")
    fun observeCaregiverAlerts(): Flow<List<ReminderEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminderEvent(event: ReminderEventEntity)

    @Query("DELETE FROM reminder_events WHERE medicineId = :medicineId")
    suspend fun deleteEventsForMedicine(medicineId: String)

    @Query("DELETE FROM reminder_events")
    suspend fun clearAllEvents()

    @Query("DELETE FROM dose_records")
    suspend fun clearAllDoses()

    @Query("DELETE FROM medicines")
    suspend fun clearAllMedicines()

    @Query("DELETE FROM family_profiles")
    suspend fun clearAllProfiles()
}
