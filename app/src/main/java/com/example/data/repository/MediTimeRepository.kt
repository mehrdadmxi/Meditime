package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.local.AuditEntry
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.FamilyRole
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MediTimeDao
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.data.local.ReminderEventEntity
import com.example.data.local.ScheduleTimeDose
import com.example.data.local.SettingsRepository
import com.example.data.local.SnoozeEntry
import com.example.data.remote.CloudDoseRecord
import com.example.data.remote.CloudFamilyProfile
import com.example.data.remote.CloudMedicine
import com.example.data.remote.FirestoreSyncRepository
import com.example.reminder.AlarmAlertService
import com.example.reminder.DoseScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

class MediTimeRepository(
    private val context: Context,
    private val dao: MediTimeDao,
    private val settingsRepository: SettingsRepository,
) {
    val allProfiles: Flow<List<FamilyProfileEntity>> = dao.observeAllProfiles()
    val allMedicines: Flow<List<MedicineEntity>> = dao.observeAllMedicines()
    val recentEvents: Flow<List<ReminderEventEntity>> = dao.observeRecentEvents()
    val caregiverAlerts: Flow<List<ReminderEventEntity>> = dao.observeCaregiverAlerts()

    fun observeMedicinesForProfile(profileId: String): Flow<List<MedicineEntity>> =
        dao.observeMedicinesForProfile(profileId)

    fun observeMedicineById(id: String): Flow<MedicineEntity?> =
        dao.observeMedicineById(id)

    fun observeDosesForProfileOnDate(profileId: String, epochDay: Long): Flow<List<DoseRecordEntity>> =
        dao.observeDosesForProfileOnDate(profileId, epochDay)

    fun observeAllDosesOnDate(epochDay: Long): Flow<List<DoseRecordEntity>> =
        dao.observeAllDosesOnDate(epochDay)

    fun observeDosesInRange(profileId: String, startEpochDay: Long, endEpochDay: Long): Flow<List<DoseRecordEntity>> =
        dao.observeDosesInRange(profileId, startEpochDay, endEpochDay)

    fun observeDosesForMedicine(medicineId: String): Flow<List<DoseRecordEntity>> =
        dao.observeDosesForMedicine(medicineId)

    fun observeDoseById(doseId: String): Flow<DoseRecordEntity?> =
        dao.observeDoseById(doseId)

    suspend fun ensureDefaultOwnerProfile() {
        val profiles = dao.getAllProfilesOnce()
        if (profiles.isEmpty()) {
            val isFa = settingsRepository.currentSettings().language == "fa"
            val defaultOwner = FamilyProfileEntity(
                id = "profile_owner_local",
                name = if (isFa) "من (پروفایل اصلی)" else "Me (Primary)",
                role = FamilyRole.OWNER.key,
                caregiverAlertsEnabled = true,
                consentGranted = true,
                isSynced = false,
            )
            dao.upsertProfile(defaultOwner)
            settingsRepository.update { it.copy(activeProfileId = defaultOwner.id) }
        }
    }

    suspend fun saveFamilyProfile(profile: FamilyProfileEntity) {
        dao.upsertProfile(profile)
    }

    suspend fun deleteFamilyProfile(profileId: String) {
        val profiles = dao.getAllProfilesOnce()
        if (profiles.size <= 1) return
        val meds = dao.getMedicinesForProfileOnce(profileId)
        meds.forEach { med ->
            deleteMedicine(med.id)
        }
        dao.deleteDosesForProfile(profileId)
        dao.deleteProfileById(profileId)
        val settings = settingsRepository.currentSettings()
        if (settings.activeProfileId == profileId) {
            val fallback = dao.getAllProfilesOnce().firstOrNull()?.id ?: "profile_owner_local"
            settingsRepository.update { it.copy(activeProfileId = fallback) }
        }
    }

    suspend fun saveMedicine(medicine: MedicineEntity) {
        val updated = medicine.copy(updatedAt = System.currentTimeMillis())
        dao.upsertMedicine(updated)
        val todayEpoch = LocalDate.now().toEpochDay()
        dao.getPendingDosesOnce()
            .filter { it.medicineId == updated.id && it.scheduledDateEpochDay >= todayEpoch }
            .forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
        dao.deleteFuturePendingDosesForMedicine(updated.id, todayEpoch)
        if (updated.isActive) {
            generateDosesForMedicine(updated, LocalDate.now(), LocalDate.now().plusDays(1))
        }
    }

    suspend fun toggleMedicineActive(medicineId: String) {
        val med = dao.getMedicineById(medicineId) ?: return
        val toggled = med.copy(isActive = !med.isActive, updatedAt = System.currentTimeMillis())
        dao.upsertMedicine(toggled)
        val todayEpoch = LocalDate.now().toEpochDay()
        if (!toggled.isActive) {
            AlarmAlertService.stop(context)
            dao.getPendingDosesOnce()
                .filter { it.medicineId == toggled.id }
                .forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
            dao.deleteFuturePendingDosesForMedicine(toggled.id, todayEpoch)
        } else {
            generateDosesForMedicine(toggled, LocalDate.now(), LocalDate.now().plusDays(1))
        }
    }

    suspend fun deleteMedicine(medicineId: String) {
        AlarmAlertService.stop(context)
        dao.getPendingDosesOnce()
            .filter { it.medicineId == medicineId }
            .forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
        dao.deleteEventsForMedicine(medicineId)
        dao.deleteDosesForMedicine(medicineId)
        dao.deleteMedicineById(medicineId)
    }

    suspend fun getNextPendingDoseForMedicine(medicineId: String): DoseRecordEntity? =
        dao.getPendingDosesOnce()
            .filter { it.medicineId == medicineId }
            .minByOrNull { it.snoozedUntilMillis ?: it.scheduledAtMillis }

    suspend fun restockMedicine(medicineId: String, addAmount: Double) {
        if (addAmount <= 0.0) return
        val med = dao.getMedicineById(medicineId) ?: return
        dao.upsertMedicine(
            med.copy(
                stockQuantity = (med.stockQuantity + addAmount).coerceAtLeast(0.0),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun refreshUpcomingDosesAndSweepMissed() {
        ensureDefaultOwnerProfile()
        val settings = settingsRepository.currentSettings()
        val today = LocalDate.now()
        val meds = dao.getAllMedicinesOnce()
        meds.filter { it.isActive }.forEach { med ->
            generateDosesForMedicine(med, today, today.plusDays(1))
        }

        val now = System.currentTimeMillis()
        val graceMs = settings.gracePeriodMinutes * 60_000L
        val pending = dao.getPendingDosesOnce()
        pending.forEach { dose ->
            val targetTime = dose.snoozedUntilMillis ?: dose.scheduledAtMillis
            if (now - targetTime > graceMs && dose.status != DoseStatus.TAKEN.key) {
                val audit = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson) + AuditEntry(
                    timestampMillis = now,
                    previousStatus = dose.status,
                    newStatus = DoseStatus.MISSED.key,
                    note = "Auto-marked missed after ${settings.gracePeriodMinutes}m grace period"
                )
                dao.upsertDose(
                    dose.copy(
                        status = DoseStatus.MISSED.key,
                        auditHistoryJson = LocalJsonCodec.encodeAuditHistory(audit),
                        updatedAt = now,
                    )
                )
                DoseScheduler.cancelDoseAlarm(context, dose.id)

                if (settings.caregiverAlertsEnabled) {
                    val profile = dao.getProfileById(dose.profileId)
                    if (profile != null && profile.caregiverAlertsEnabled && profile.consentGranted) {
                        val alertId = "alert_${dose.id}"
                        dao.insertReminderEvent(
                            ReminderEventEntity(
                                id = alertId,
                                doseId = dose.id,
                                medicineId = dose.medicineId,
                                profileId = dose.profileId,
                                medicineName = dose.medicineName,
                                scheduledAtMillis = dose.scheduledAtMillis,
                                triggeredAtMillis = now,
                                status = "OVERDUE_CAREGIVER_ALERT",
                                message = "${profile.name}: ${dose.medicineName} (${dose.scheduledTime})",
                            )
                        )
                        val uid = if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                            Firebase.auth.currentUser?.uid
                        } else null
                        if (uid != null) {
                            runCatching {
                                FirestoreSyncRepository(context).createCaregiverAlert(
                                    alertId = alertId,
                                    alert = com.example.data.remote.CloudCaregiverAlert(
                                        userId = uid,
                                        profileId = sanitizeFirestoreId(profile.id),
                                        profileName = profile.name,
                                        medicineName = dose.medicineName,
                                        scheduledTime = dose.scheduledTime,
                                        status = "OVERDUE",
                                    )
                                )
                            }
                        }
                    }
                }
            } else if (now - targetTime >= 90_000L && dose.status == DoseStatus.UPCOMING.key) {
                dao.upsertDose(
                    dose.copy(
                        status = DoseStatus.DUE_NOW.key,
                        updatedAt = now,
                    )
                )
            }
        }
    }

    suspend fun syncAlarmSchedulesWithSettings() {
        val enabled = settingsRepository.currentSettings().notificationsEnabled
        val pending = dao.getPendingDosesOnce()
        if (!enabled) {
            AlarmAlertService.stop(context)
            pending.forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
        } else {
            pending.forEach { DoseScheduler.scheduleDoseAlarm(context, it) }
        }
    }

    private suspend fun generateDosesForMedicine(
        medicine: MedicineEntity,
        fromDate: LocalDate,
        toDate: LocalDate,
    ) {
        if (!medicine.isActive) return
        if (medicine.frequencyType == FrequencyType.AS_NEEDED.key) return

        val entries = LocalJsonCodec.decodeScheduleEntries(medicine.scheduleEntriesJson)
        if (entries.isEmpty()) return

        val selectedDays = medicine.selectedDaysCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()

        var day = fromDate
        while (!day.isAfter(toDate)) {
            val epochDay = day.toEpochDay()
            val afterStart = epochDay >= medicine.startDateEpochDay
            val beforeEnd = medicine.endDateEpochDay == null || epochDay <= medicine.endDateEpochDay
            val dayMatch = selectedDays.isEmpty() || selectedDays.contains(day.dayOfWeek.value)

            if (afterStart && beforeEnd && dayMatch) {
                entries.forEach { entry ->
                    val timeParsed = runCatching { LocalTime.parse(entry.time) }.getOrNull() ?: return@forEach
                    val scheduledAt = day.atTime(timeParsed)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()

                    val existing = dao.findDoseByKey(medicine.id, medicine.profileId, epochDay, entry.time)
                    if (existing == null) {
                        val now = System.currentTimeMillis()
                        val doseId = "dose_${medicine.id}_${epochDay}_${entry.time.replace(":", "")}"
                        val withinCurrentMinuteGrace = (now - scheduledAt) in 0L..90_000L
                        val initialStatus = if (scheduledAt > now || withinCurrentMinuteGrace) {
                            DoseStatus.UPCOMING.key
                        } else {
                            DoseStatus.DUE_NOW.key
                        }
                        val dose = DoseRecordEntity(
                            id = doseId,
                            medicineId = medicine.id,
                            profileId = medicine.profileId,
                            medicineName = medicine.name,
                            medicineType = medicine.type,
                            medicineImagePath = medicine.imagePath,
                            dosageAmount = entry.dosageAmount,
                            dosageUnit = entry.dosageUnit,
                            instructions = medicine.instructions,
                            scheduledDateEpochDay = epochDay,
                            scheduledTime = entry.time,
                            scheduledAtMillis = scheduledAt,
                            status = initialStatus,
                            isDemo = medicine.isDemo,
                        )
                        val rowId = dao.insertDoseIgnoreDuplicate(dose)
                        if (rowId != -1L && initialStatus == DoseStatus.UPCOMING.key && settingsRepository.currentSettings().notificationsEnabled) {
                            DoseScheduler.scheduleDoseAlarm(context, dose)
                        }
                    }
                }
            }
            day = day.plusDays(1)
        }
    }

    suspend fun confirmDoseTaken(doseId: String) {
        val dose = dao.getDoseById(doseId) ?: return
        val now = System.currentTimeMillis()
        val wasAlreadyTaken = dose.status == DoseStatus.TAKEN.key
        val audit = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson) + AuditEntry(
            timestampMillis = now,
            previousStatus = dose.status,
            newStatus = DoseStatus.TAKEN.key,
            note = "User confirmed intake"
        )
        dao.upsertDose(
            dose.copy(
                status = DoseStatus.TAKEN.key,
                takenAtMillis = now,
                snoozedUntilMillis = null,
                auditHistoryJson = LocalJsonCodec.encodeAuditHistory(audit),
                updatedAt = now,
            )
        )
        AlarmAlertService.stop(context)
        DoseScheduler.cancelDoseAlarm(context, dose.id)

        dao.insertReminderEvent(
            ReminderEventEntity(
                id = UUID.randomUUID().toString(),
                doseId = dose.id,
                medicineId = dose.medicineId,
                profileId = dose.profileId,
                medicineName = dose.medicineName,
                scheduledAtMillis = dose.scheduledAtMillis,
                triggeredAtMillis = now,
                status = "ACKNOWLEDGED",
                message = "Dose confirmed taken",
            )
        )

        // Deduct stock ONLY when dosage unit accurately matches stock unit (no guessing!)
        if (!wasAlreadyTaken) {
            val med = dao.getMedicineById(dose.medicineId)
            if (med != null && med.stockQuantity > 0.0) {
                val doseUnitNorm = normalizeUnit(dose.dosageUnit)
                val stockUnitNorm = normalizeUnit(med.stockUnit)
                if (doseUnitNorm.isNotEmpty() && doseUnitNorm == stockUnitNorm) {
                    val remaining = (med.stockQuantity - dose.dosageAmount).coerceAtLeast(0.0)
                    dao.upsertMedicine(
                        med.copy(
                            stockQuantity = remaining,
                            updatedAt = now,
                        )
                    )
                }
            }
        }
    }

    suspend fun recordAsNeededDose(medicine: MedicineEntity) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val timeStr = LocalTime.now().let { String.format("%02d:%02d", it.hour, it.minute) }
        val doseId = "prn_${medicine.id}_$now"
        val dose = DoseRecordEntity(
            id = doseId,
            medicineId = medicine.id,
            profileId = medicine.profileId,
            medicineName = medicine.name,
            medicineType = medicine.type,
            medicineImagePath = medicine.imagePath,
            dosageAmount = medicine.dosageAmount,
            dosageUnit = medicine.dosageUnit,
            instructions = medicine.instructions,
            scheduledDateEpochDay = today.toEpochDay(),
            scheduledTime = timeStr,
            scheduledAtMillis = now,
            status = DoseStatus.TAKEN.key,
            takenAtMillis = now,
            isDemo = medicine.isDemo,
        )
        dao.upsertDose(dose)
        val doseUnitNorm = normalizeUnit(medicine.dosageUnit)
        val stockUnitNorm = normalizeUnit(medicine.stockUnit)
        if (medicine.stockQuantity > 0.0 && doseUnitNorm == stockUnitNorm) {
            dao.upsertMedicine(
                medicine.copy(
                    stockQuantity = (medicine.stockQuantity - medicine.dosageAmount).coerceAtLeast(0.0),
                    updatedAt = now,
                )
            )
        }
    }

    suspend fun snoozeDose(doseId: String, minutes: Int) {
        val dose = dao.getDoseById(doseId) ?: return
        val now = System.currentTimeMillis()
        val until = now + minutes * 60_000L
        val snoozeHistory = LocalJsonCodec.decodeSnoozeHistory(dose.snoozeHistoryJson) + SnoozeEntry(
            snoozedAtMillis = now,
            snoozedUntilMillis = until,
            minutes = minutes,
        )
        val updated = dose.copy(
            status = DoseStatus.SNOOZED.key,
            snoozedUntilMillis = until,
            snoozeHistoryJson = LocalJsonCodec.encodeSnoozeHistory(snoozeHistory),
            updatedAt = now,
        )
        dao.upsertDose(updated)
        AlarmAlertService.stop(context)
        DoseScheduler.cancelDoseAlarm(context, dose.id)
        if (settingsRepository.currentSettings().notificationsEnabled) {
            DoseScheduler.scheduleDoseAlarm(context, updated)
        }
    }

    suspend fun skipDose(doseId: String) {
        val dose = dao.getDoseById(doseId) ?: return
        val now = System.currentTimeMillis()
        val audit = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson) + AuditEntry(
            timestampMillis = now,
            previousStatus = dose.status,
            newStatus = DoseStatus.SKIPPED.key,
            note = "User skipped dose"
        )
        dao.upsertDose(
            dose.copy(
                status = DoseStatus.SKIPPED.key,
                snoozedUntilMillis = null,
                auditHistoryJson = LocalJsonCodec.encodeAuditHistory(audit),
                updatedAt = now,
            )
        )
        AlarmAlertService.stop(context)
        DoseScheduler.cancelDoseAlarm(context, dose.id)
    }

    suspend fun manuallyCorrectDoseStatus(
        doseId: String,
        newStatus: DoseStatus,
        note: String,
    ) {
        val dose = dao.getDoseById(doseId) ?: return
        val now = System.currentTimeMillis()
        val audit = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson) + AuditEntry(
            timestampMillis = now,
            previousStatus = dose.status,
            newStatus = newStatus.key,
            note = note.ifBlank { "Manual correction" },
        )
        dao.upsertDose(
            dose.copy(
                status = newStatus.key,
                takenAtMillis = if (newStatus == DoseStatus.TAKEN) (dose.takenAtMillis ?: now) else null,
                auditHistoryJson = LocalJsonCodec.encodeAuditHistory(audit),
                updatedAt = now,
            )
        )
    }

    suspend fun saveLocalImageFromUri(uri: Uri, prefix: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val bitmap = BitmapFactory.decodeStream(input)
            input.close()
            if (bitmap == null) return@withContext null
            saveBitmapLocally(bitmap, prefix)
        }.getOrNull()
    }

    suspend fun saveBitmapLocally(bitmap: Bitmap, prefix: String): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "med_images").apply { mkdirs() }
        val file = File(dir, "${prefix}_${UUID.randomUUID()}.jpg")
        val maxDim = 960
        val ratio = maxOf(bitmap.width, bitmap.height).toFloat() / maxDim.toFloat()
        val scaled = if (ratio > 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width / ratio).toInt().coerceAtLeast(1),
                (bitmap.height / ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        FileOutputStream(file).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        file.absolutePath
    }

    suspend fun seedDemoData(profileId: String, isPersian: Boolean) {
        val today = LocalDate.now().toEpochDay()
        val demoMeds = listOf(
            MedicineEntity(
                id = "demo_metformin_$profileId",
                profileId = profileId,
                name = if (isPersian) "متفورمین (آزمایشی)" else "Metformin (Demo)",
                brand = "Glucophage",
                activeIngredient = "Metformin HCl",
                type = MedicineType.TABLET.key,
                strength = "500 mg",
                dosageAmount = 1.0,
                dosageUnit = if (isPersian) "قرص" else "tablet",
                frequencyType = FrequencyType.THREE_TIMES_DAILY.key,
                scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(
                    listOf(
                        ScheduleTimeDose("08:00", 1.0, if (isPersian) "قرص" else "tablet"),
                        ScheduleTimeDose("14:00", 1.0, if (isPersian) "قرص" else "tablet"),
                        ScheduleTimeDose("21:00", 1.0, if (isPersian) "قرص" else "tablet"),
                    )
                ),
                startDateEpochDay = today,
                instructions = if (isPersian) "همراه با غذا مصرف شود (داده آزمایشی)" else "Take with meal (Demo schedule)",
                stockQuantity = 24.0,
                stockUnit = if (isPersian) "قرص" else "tablet",
                refillThreshold = 6.0,
                isActive = true,
                isDemo = true,
            ),
            MedicineEntity(
                id = "demo_vitd_$profileId",
                profileId = profileId,
                name = if (isPersian) "ویتامین D3 (آزمایشی)" else "Vitamin D (Demo)",
                brand = "D-Vit",
                activeIngredient = "Cholecalciferol",
                type = MedicineType.CAPSULE.key,
                strength = "1000 IU",
                dosageAmount = 1.0,
                dosageUnit = if (isPersian) "کپسول" else "capsule",
                frequencyType = FrequencyType.ONCE_DAILY.key,
                scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(
                    listOf(ScheduleTimeDose("10:00", 1.0, if (isPersian) "کپسول" else "capsule"))
                ),
                startDateEpochDay = today,
                instructions = if (isPersian) "پس از صبحانه (داده آزمایشی)" else "After breakfast (Demo schedule)",
                stockQuantity = 4.0,
                stockUnit = if (isPersian) "کپسول" else "capsule",
                refillThreshold = 5.0,
                isActive = true,
                isDemo = true,
            ),
            MedicineEntity(
                id = "demo_multi_$profileId",
                profileId = profileId,
                name = if (isPersian) "مولتی‌ویتامین (آزمایشی)" else "Multivitamin (Demo)",
                brand = "DailyCare",
                activeIngredient = "Vitamins & Minerals",
                type = MedicineType.TABLET.key,
                strength = "Daily",
                dosageAmount = 1.0,
                dosageUnit = if (isPersian) "قرص" else "tablet",
                frequencyType = FrequencyType.ONCE_DAILY.key,
                scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(
                    listOf(ScheduleTimeDose("19:00", 1.0, if (isPersian) "قرص" else "tablet"))
                ),
                startDateEpochDay = today,
                instructions = if (isPersian) "همراه آب کافی (داده آزمایشی)" else "With water (Demo schedule)",
                stockQuantity = 30.0,
                stockUnit = if (isPersian) "قرص" else "tablet",
                refillThreshold = 5.0,
                isActive = true,
                isDemo = true,
            ),
        )
        demoMeds.forEach { saveMedicine(it) }
    }

    suspend fun clearDemoData() {
        dao.getAllMedicinesOnce()
            .filter { it.isDemo }
            .forEach { med ->
                dao.getPendingDosesOnce()
                    .filter { it.medicineId == med.id }
                    .forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
            }
        dao.deleteDemoDoses()
        dao.deleteDemoMedicines()
    }

    suspend fun exportBackupJson(): String {
        val profiles = dao.getAllProfilesOnce()
        val meds = dao.getAllMedicinesOnce()
        val doses = dao.getAllDosesOnce()
        val root = JSONObject().apply {
            put("app", "MediTime")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("profiles", JSONArray().apply {
                profiles.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("role", p.role)
                        put("caregiverAlertsEnabled", p.caregiverAlertsEnabled)
                        put("consentGranted", p.consentGranted)
                        put("createdAt", p.createdAt)
                    })
                }
            })
            put("medicines", JSONArray().apply {
                meds.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("profileId", m.profileId)
                        put("name", m.name)
                        put("brand", m.brand ?: "")
                        put("activeIngredient", m.activeIngredient ?: "")
                        put("type", m.type)
                        put("strength", m.strength ?: "")
                        put("dosageAmount", m.dosageAmount)
                        put("dosageUnit", m.dosageUnit)
                        put("frequencyType", m.frequencyType)
                        put("intervalHours", m.intervalHours)
                        put("scheduleEntriesJson", m.scheduleEntriesJson)
                        put("startDateEpochDay", m.startDateEpochDay)
                        put("endDateEpochDay", m.endDateEpochDay ?: -1L)
                        put("selectedDaysCsv", m.selectedDaysCsv)
                        put("instructions", m.instructions ?: "")
                        put("stockQuantity", m.stockQuantity)
                        put("stockUnit", m.stockUnit)
                        put("refillThreshold", m.refillThreshold)
                        put("expirationEpochDay", m.expirationEpochDay ?: -1L)
                        put("isActive", m.isActive)
                    })
                }
            })
            put("doses", JSONArray().apply {
                doses.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("medicineId", d.medicineId)
                        put("profileId", d.profileId)
                        put("medicineName", d.medicineName)
                        put("medicineType", d.medicineType)
                        put("dosageAmount", d.dosageAmount)
                        put("dosageUnit", d.dosageUnit)
                        put("scheduledDateEpochDay", d.scheduledDateEpochDay)
                        put("scheduledTime", d.scheduledTime)
                        put("scheduledAtMillis", d.scheduledAtMillis)
                        put("status", d.status)
                        put("takenAtMillis", d.takenAtMillis ?: -1L)
                        put("reminderAttempts", d.reminderAttempts)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = runCatching {
        val root = JSONObject(rawJson)
        val profilesArr = root.optJSONArray("profiles") ?: JSONArray()
        val medsArr = root.optJSONArray("medicines") ?: JSONArray()
        val dosesArr = root.optJSONArray("doses") ?: JSONArray()

        var importedCount = 0
        for (i in 0 until profilesArr.length()) {
            val p = profilesArr.getJSONObject(i)
            dao.upsertProfile(
                FamilyProfileEntity(
                    id = p.getString("id"),
                    name = p.getString("name"),
                    role = p.optString("role", FamilyRole.FAMILY_MEMBER.key),
                    caregiverAlertsEnabled = p.optBoolean("caregiverAlertsEnabled", false),
                    consentGranted = p.optBoolean("consentGranted", false),
                    createdAt = p.optLong("createdAt", System.currentTimeMillis()),
                )
            )
            importedCount++
        }

        for (i in 0 until medsArr.length()) {
            val m = medsArr.getJSONObject(i)
            val endDay = m.optLong("endDateEpochDay", -1L).takeIf { it > 0 }
            val expDay = m.optLong("expirationEpochDay", -1L).takeIf { it > 0 }
            dao.upsertMedicine(
                MedicineEntity(
                    id = m.getString("id"),
                    profileId = m.getString("profileId"),
                    name = m.getString("name"),
                    brand = m.optString("brand").takeIf { it.isNotBlank() },
                    activeIngredient = m.optString("activeIngredient").takeIf { it.isNotBlank() },
                    type = m.optString("type", MedicineType.TABLET.key),
                    strength = m.optString("strength").takeIf { it.isNotBlank() },
                    dosageAmount = m.optDouble("dosageAmount", 1.0),
                    dosageUnit = m.optString("dosageUnit", "tablet"),
                    frequencyType = m.optString("frequencyType", FrequencyType.ONCE_DAILY.key),
                    intervalHours = m.optInt("intervalHours", 8),
                    scheduleEntriesJson = m.optString("scheduleEntriesJson", "[]"),
                    startDateEpochDay = m.optLong("startDateEpochDay", LocalDate.now().toEpochDay()),
                    endDateEpochDay = endDay,
                    selectedDaysCsv = m.optString("selectedDaysCsv", "1,2,3,4,5,6,7"),
                    instructions = m.optString("instructions").takeIf { it.isNotBlank() },
                    stockQuantity = m.optDouble("stockQuantity", 0.0),
                    stockUnit = m.optString("stockUnit", "tablet"),
                    refillThreshold = m.optDouble("refillThreshold", 5.0),
                    expirationEpochDay = expDay,
                    isActive = m.optBoolean("isActive", true),
                )
            )
            importedCount++
        }

        for (i in 0 until dosesArr.length()) {
            val d = dosesArr.getJSONObject(i)
            val takenAt = d.optLong("takenAtMillis", -1L).takeIf { it > 0 }
            dao.upsertDose(
                DoseRecordEntity(
                    id = d.getString("id"),
                    medicineId = d.getString("medicineId"),
                    profileId = d.getString("profileId"),
                    medicineName = d.getString("medicineName"),
                    medicineType = d.optString("medicineType", MedicineType.TABLET.key),
                    dosageAmount = d.optDouble("dosageAmount", 1.0),
                    dosageUnit = d.optString("dosageUnit", "tablet"),
                    scheduledDateEpochDay = d.getLong("scheduledDateEpochDay"),
                    scheduledTime = d.getString("scheduledTime"),
                    scheduledAtMillis = d.getLong("scheduledAtMillis"),
                    status = d.optString("status", DoseStatus.UPCOMING.key),
                    takenAtMillis = takenAt,
                    reminderAttempts = d.optInt("reminderAttempts", 0),
                )
            )
            importedCount++
        }
        importedCount
    }

    suspend fun deleteAllPersonalData() {
        AlarmAlertService.stop(context)
        dao.getPendingDosesOnce().forEach { DoseScheduler.cancelDoseAlarm(context, it.id) }
        dao.clearAllEvents()
        dao.clearAllDoses()
        dao.clearAllMedicines()
        dao.clearAllProfiles()
        ensureDefaultOwnerProfile()
    }

    suspend fun syncWithCloudIfSignedIn(): Result<Int> {
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            return Result.failure(IllegalStateException("Cloud sync is not configured in this build."))
        }
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return Result.failure(IllegalStateException("Not signed in with Google."))

        return try {
            val remote = FirestoreSyncRepository(context)
            remote.upsertUserAccount(
                displayName = currentUser.displayName ?: "MediTime User",
                email = currentUser.email
            ).getOrThrow()

            val profiles = dao.getAllProfilesOnce()
            val meds = dao.getAllMedicinesOnce().filter { !it.isDemo }
            val doses = dao.getAllDosesOnce().filter { !it.isDemo }.take(100)

            var count = 0
            profiles.forEach { p ->
                val safeId = sanitizeFirestoreId(p.id)
                remote.saveProfile(
                    safeId,
                    CloudFamilyProfile(
                        userId = currentUser.uid,
                        name = p.name,
                        role = p.role,
                        caregiverAlertsEnabled = p.caregiverAlertsEnabled,
                        consentGranted = p.consentGranted,
                    )
                ).getOrThrow()
                count++
            }
            meds.forEach { m ->
                val safeId = sanitizeFirestoreId(m.id)
                val schedSummary = LocalJsonCodec.decodeScheduleEntries(m.scheduleEntriesJson)
                    .joinToString(", ") { "${it.time} (${it.dosageAmount} ${it.dosageUnit})" }
                remote.saveMedicine(
                    safeId,
                    CloudMedicine(
                        userId = currentUser.uid,
                        profileId = sanitizeFirestoreId(m.profileId),
                        name = m.name,
                        brand = m.brand,
                        activeIngredient = m.activeIngredient,
                        type = MedicineType.fromKey(m.type).key,
                        strength = m.strength,
                        dosageAmount = m.dosageAmount.coerceAtLeast(0.01),
                        dosageUnit = m.dosageUnit,
                        frequencyType = m.frequencyType,
                        scheduleSummary = schedSummary,
                        stockQuantity = m.stockQuantity.coerceAtLeast(0.0),
                        stockUnit = m.stockUnit,
                        refillThreshold = m.refillThreshold.coerceAtLeast(0.0),
                        isActive = m.isActive,
                    )
                ).getOrThrow()
                count++
            }
            doses.forEach { d ->
                val safeId = sanitizeFirestoreId(d.id)
                remote.saveDoseRecord(
                    safeId,
                    CloudDoseRecord(
                        userId = currentUser.uid,
                        medicineId = sanitizeFirestoreId(d.medicineId),
                        profileId = sanitizeFirestoreId(d.profileId),
                        medicineName = d.medicineName,
                        dosageLabel = "${d.dosageAmount} ${d.dosageUnit}",
                        scheduledDate = LocalDate.ofEpochDay(d.scheduledDateEpochDay).toString(),
                        scheduledTime = d.scheduledTime,
                        status = d.status,
                        takenAtMillis = d.takenAtMillis ?: 0L,
                        reminderAttempts = d.reminderAttempts,
                    )
                ).getOrThrow()
                count++
            }
            dao.markAllProfilesSynced(true)
            settingsRepository.update { it.copy(lastSyncMillis = System.currentTimeMillis()) }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MediTimeRepository", "Cloud sync failed", e)
            Result.failure(e)
        }
    }

    private fun sanitizeFirestoreId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "item" }

    private fun normalizeUnit(unit: String): String {
        val u = unit.trim().lowercase()
        return when (u) {
            "قرص", "tablet", "tablets", "tab", "tabs" -> "tablet"
            "کپسول", "capsule", "capsules", "cap", "caps" -> "capsule"
            "میلی‌لیتر", "ml", "cc" -> "ml"
            "قطره", "drop", "drops" -> "drop"
            "عدد", "unit", "dose", "doses" -> "unit"
            else -> u
        }
    }

    companion object {
        fun generateIntervalTimes(intervalHours: Int, startHour: Int = 8, startMinute: Int = 0): List<String> {
            val safeInterval = intervalHours.coerceIn(1, 24)
            val count = (24 / safeInterval).coerceIn(1, 12)
            return (0 until count).map { idx ->
                val hour = (startHour + idx * safeInterval) % 24
                String.format(java.util.Locale.US, "%02d:%02d", hour, startMinute.coerceIn(0, 59))
            }
        }
    }
}
