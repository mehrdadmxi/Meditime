package com.example

import android.app.AlarmManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.calendar.JalaliCalendar
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.FamilyRole
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MediTimeDatabase
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.data.local.ScheduleTimeDose
import com.example.data.local.SettingsRepository
import com.example.data.repository.MediTimeRepository
import com.example.reminder.DoseScheduler
import com.example.report.PdfReportGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Implements(PdfDocument::class)
class ShadowPdfDocumentCompat {
    @Implementation
    fun __constructor__() {
        // Skip native PDFium allocation under host JVM Robolectric
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        return ReflectionHelpers.callConstructor(
            PdfDocument.Page::class.java,
            ReflectionHelpers.ClassParameter.from(Canvas::class.java, Canvas()),
            ReflectionHelpers.ClassParameter.from(PdfDocument.PageInfo::class.java, pageInfo)
        )
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        // No-op in JVM test shadow
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        out.write("%PDF-1.4\n%MediTime-Robolectric-Test\n%%EOF\n".toByteArray(Charsets.UTF_8))
    }

    @Implementation
    fun close() {
        // No-op in JVM test shadow
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], manifest = Config.NONE, shadows = [ShadowPdfDocumentCompat::class])
class MediTimeFlowIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: MediTimeDatabase
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var repository: MediTimeRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MediTimeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepo = SettingsRepository(context)
        repository = MediTimeRepository(context, db.mediTimeDao(), settingsRepo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun intervalCalculator_generatesExpectedHours() {
        assertEquals(listOf("08:00", "14:00", "20:00", "02:00"), MediTimeRepository.generateIntervalTimes(6))
        assertEquals(listOf("08:00", "16:00", "00:00"), MediTimeRepository.generateIntervalTimes(8))
        assertEquals(listOf("08:00", "20:00"), MediTimeRepository.generateIntervalTimes(12))
    }

    @Test
    fun asNeededMedicine_doesNotCreateRecurringDoses_andLogsManualPrnIntake() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        val today = LocalDate.now().toEpochDay()
        val med = MedicineEntity(
            id = "med_prn_1",
            profileId = "profile_owner_local",
            name = "Ibuprofen",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            frequencyType = FrequencyType.AS_NEEDED.key,
            scheduleEntriesJson = "[]",
            startDateEpochDay = today,
            stockQuantity = 10.0,
            stockUnit = "tablet",
            refillThreshold = 2.0,
            isActive = true,
        )

        repository.saveMedicine(med)
        val generatedDoses = repository.observeDosesForProfileOnDate("profile_owner_local", today).first()
        assertTrue("AS_NEEDED should create zero automatic scheduled doses", generatedDoses.isEmpty())

        repository.recordAsNeededDose(med)
        val afterPrn = repository.observeDosesForProfileOnDate("profile_owner_local", today).first()
        assertEquals(1, afterPrn.size)
        assertEquals(DoseStatus.TAKEN.key, afterPrn.first().status)

        val updatedMed = db.mediTimeDao().getMedicineById(med.id)
        assertNotNull(updatedMed)
        // Bilingual unit matching ("قرص" == "tablet") deducts accurately
        assertEquals(9.0, updatedMed!!.stockQuantity, 0.001)
    }

    @Test
    fun doseTakenSnoozeSkipCorrection_updatesAuditHistoryAndStock() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        val today = LocalDate.now()
        val med = MedicineEntity(
            id = "med_daily_1",
            profileId = "profile_owner_local",
            name = "Metformin",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "tablet",
            frequencyType = FrequencyType.TWICE_DAILY.key,
            scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(
                listOf(
                    ScheduleTimeDose("08:00", 1.0, "tablet"),
                    ScheduleTimeDose("23:55", 2.0, "tablet"),
                )
            ),
            startDateEpochDay = today.toEpochDay(),
            stockQuantity = 20.0,
            stockUnit = "tablet",
            refillThreshold = 5.0,
            isActive = true,
        )
        repository.saveMedicine(med)

        val todayDoses = repository.observeDosesForProfileOnDate("profile_owner_local", today.toEpochDay()).first()
        assertEquals(2, todayDoses.size)

        val firstDose = todayDoses[0]
        val secondDose = todayDoses[1]

        // Confirm first dose twice -> deducts stock only once
        repository.confirmDoseTaken(firstDose.id)
        repository.confirmDoseTaken(firstDose.id)
        assertEquals(DoseStatus.TAKEN.key, db.mediTimeDao().getDoseById(firstDose.id)?.status)
        assertEquals(19.0, db.mediTimeDao().getMedicineById(med.id)!!.stockQuantity, 0.001)

        // Snooze second dose, then skip, then manually correct to TAKEN with audit log
        repository.snoozeDose(secondDose.id, 10)
        val snoozed = db.mediTimeDao().getDoseById(secondDose.id)!!
        assertEquals(DoseStatus.SNOOZED.key, snoozed.status)
        assertNotNull(snoozed.snoozedUntilMillis)

        repository.skipDose(secondDose.id)
        assertEquals(DoseStatus.SKIPPED.key, db.mediTimeDao().getDoseById(secondDose.id)?.status)

        repository.manuallyCorrectDoseStatus(secondDose.id, DoseStatus.TAKEN, "Taken late")
        val corrected = db.mediTimeDao().getDoseById(secondDose.id)!!
        assertEquals(DoseStatus.TAKEN.key, corrected.status)
        val audits = LocalJsonCodec.decodeAuditHistory(corrected.auditHistoryJson)
        assertTrue(audits.any { it.previousStatus == DoseStatus.SKIPPED.key && it.newStatus == DoseStatus.TAKEN.key && it.note == "Taken late" })
    }

    @Test
    fun missedSweep_emitsCaregiverAlertOnlyWithExplicitConsent() = runBlocking {
        val consentedProfile = FamilyProfileEntity(
            id = "prof_consented",
            name = "Grandma",
            role = FamilyRole.FAMILY_MEMBER.key,
            caregiverAlertsEnabled = true,
            consentGranted = true,
        )
        val unconsentedProfile = FamilyProfileEntity(
            id = "prof_private",
            name = "Uncle",
            role = FamilyRole.FAMILY_MEMBER.key,
            caregiverAlertsEnabled = true,
            consentGranted = false,
        )
        repository.saveFamilyProfile(consentedProfile)
        repository.saveFamilyProfile(unconsentedProfile)

        val pastTimeMillis = System.currentTimeMillis() - (90 * 60_000L)
        val today = LocalDate.now().toEpochDay()
        val overdueConsented = com.example.data.local.DoseRecordEntity(
            id = "dose_overdue_consented",
            medicineId = "m1",
            profileId = consentedProfile.id,
            medicineName = "Aspirin",
            medicineType = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "tablet",
            scheduledDateEpochDay = today,
            scheduledTime = "07:00",
            scheduledAtMillis = pastTimeMillis,
            status = DoseStatus.DUE_NOW.key,
        )
        val overduePrivate = overdueConsented.copy(
            id = "dose_overdue_private",
            profileId = unconsentedProfile.id,
            medicineName = "Vitamin C",
        )
        db.mediTimeDao().upsertDose(overdueConsented)
        db.mediTimeDao().upsertDose(overduePrivate)

        repository.refreshUpcomingDosesAndSweepMissed()

        assertEquals(DoseStatus.MISSED.key, db.mediTimeDao().getDoseById(overdueConsented.id)?.status)
        assertEquals(DoseStatus.MISSED.key, db.mediTimeDao().getDoseById(overduePrivate.id)?.status)

        val alerts = repository.caregiverAlerts.first()
        assertEquals(1, alerts.size)
        assertEquals("dose_overdue_consented", alerts.first().doseId)
    }

    @Test
    fun jsonBackupExportDeleteAndImport_roundTripsProfilesMedicinesAndDoses() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        repository.seedDemoData("profile_owner_local", isPersian = true)
        val backupJson = repository.exportBackupJson()

        repository.deleteAllPersonalData()
        assertTrue(db.mediTimeDao().getAllMedicinesOnce().isEmpty())

        val result = repository.importBackupJson(backupJson)
        assertTrue(result.isSuccess)
        assertEquals(3, db.mediTimeDao().getAllMedicinesOnce().size)
    }

    @Test
    fun pdfReportGenerator_producesValidPdfInPersianAndEnglish() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        repository.seedDemoData("profile_owner_local", isPersian = true)
        val today = LocalDate.now()
        val meds = db.mediTimeDao().getAllMedicinesOnce()
        val doses = db.mediTimeDao().getAllDosesOnce()

        val faContent = PdfReportGenerator.buildReportContent(
            profileName = "مادربزرگ",
            startDate = today.minusDays(6),
            endDate = today,
            medicines = meds,
            doses = doses,
            calendarType = "jalali",
            isPersian = true,
            is24h = true,
        )
        assertTrue(faContent.title.contains("گزارش مصرف"))
        assertTrue(faContent.patientLine.contains("مادربزرگ"))
        assertEquals(meds.size, faContent.medicineLines.size)
        assertEquals(doses.size, faContent.doseLines.size)

        val enContent = PdfReportGenerator.buildReportContent(
            profileName = "Grandma",
            startDate = today.minusDays(6),
            endDate = today,
            medicines = meds,
            doses = doses,
            calendarType = "gregorian",
            isPersian = false,
            is24h = false,
        )
        assertTrue(enContent.title.contains("Medication Adherence"))
        assertTrue(enContent.patientLine.contains("Grandma"))

        val faPdf = PdfReportGenerator.generateMedicationReportPdf(
            context = context,
            profileName = "مادربزرگ",
            startDate = today.minusDays(6),
            endDate = today,
            medicines = meds,
            doses = doses,
            calendarType = "jalali",
            isPersian = true,
            is24h = true,
        )
        assertTrue(faPdf.exists() && faPdf.length() > 20)
        assertEquals("%PDF", faPdf.readText().take(4))

        val enPdf = PdfReportGenerator.generateMedicationReportPdf(
            context = context,
            profileName = "Grandma",
            startDate = today.minusDays(6),
            endDate = today,
            medicines = meds,
            doses = doses,
            calendarType = "gregorian",
            isPersian = false,
            is24h = false,
        )
        assertTrue(enPdf.exists() && enPdf.length() > 20)
        assertEquals("%PDF", enPdf.readText().take(4))
    }

    @Test
    fun doseScheduler_schedulesAndCancelsFutureAlarmWhenPaused() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        val futureTime = LocalTime.now().plusHours(2)
        val futureStr = String.format("%02d:%02d", futureTime.hour, futureTime.minute)
        val futureDay = if (futureTime.isBefore(LocalTime.now())) LocalDate.now().plusDays(1) else LocalDate.now()
        val futureAtMillis = futureDay.atTime(futureTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val dose = com.example.data.local.DoseRecordEntity(
            id = "dose_future_alarm_1",
            medicineId = "med_alarm_1",
            profileId = "profile_owner_local",
            medicineName = "Atorvastatin",
            medicineType = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "tablet",
            scheduledDateEpochDay = futureDay.toEpochDay(),
            scheduledTime = futureStr,
            scheduledAtMillis = futureAtMillis,
            status = DoseStatus.UPCOMING.key,
        )
        val med = MedicineEntity(
            id = "med_alarm_1",
            profileId = "profile_owner_local",
            name = "Atorvastatin",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "tablet",
            frequencyType = FrequencyType.ONCE_DAILY.key,
            scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(listOf(ScheduleTimeDose(futureStr, 1.0, "tablet"))),
            startDateEpochDay = futureDay.toEpochDay(),
            isActive = true,
        )
        db.mediTimeDao().upsertMedicine(med)
        db.mediTimeDao().upsertDose(dose)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        DoseScheduler.scheduleDoseAlarm(context, dose)
        assertFalse(shadowAlarmManager.scheduledAlarms.isEmpty())

        repository.toggleMedicineActive(med.id)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun syncAlarmSchedulesWithSettings_cancelsAndReschedulesPendingAlarms() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        val futureTime = LocalTime.now().plusHours(3)
        val futureStr = String.format("%02d:%02d", futureTime.hour, futureTime.minute)
        val futureDay = if (futureTime.isBefore(LocalTime.now())) LocalDate.now().plusDays(1) else LocalDate.now()
        val futureAtMillis = futureDay.atTime(futureTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val med = MedicineEntity(
            id = "med_sync_alarm_1",
            profileId = "profile_owner_local",
            name = "Levothyroxine",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "tablet",
            frequencyType = FrequencyType.ONCE_DAILY.key,
            scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(listOf(ScheduleTimeDose(futureStr, 1.0, "tablet"))),
            startDateEpochDay = futureDay.toEpochDay(),
            isActive = true,
        )
        repository.saveMedicine(med)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        assertFalse(shadowAlarmManager.scheduledAlarms.isEmpty())

        settingsRepo.update { it.copy(notificationsEnabled = false) }
        repository.syncAlarmSchedulesWithSettings()
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())

        settingsRepo.update { it.copy(notificationsEnabled = true) }
        repository.syncAlarmSchedulesWithSettings()
        assertFalse(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun doseNotification_attachesSavedMedicinePhotoWhenPresent() {
        val tempPhoto = java.io.File(context.filesDir, "alarm_notif_photo.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
            java.io.FileOutputStream(this).use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        val decoded = DoseScheduler.decodeSampledBitmap(tempPhoto.absolutePath)
        assertNotNull(decoded)

        val dose = com.example.data.local.DoseRecordEntity(
            id = "dose_with_photo_1",
            medicineId = "med_photo_1",
            profileId = "profile_owner_local",
            medicineName = "Amoxicillin",
            medicineType = MedicineType.CAPSULE.key,
            medicineImagePath = tempPhoto.absolutePath,
            dosageAmount = 1.0,
            dosageUnit = "capsule",
            scheduledDateEpochDay = LocalDate.now().toEpochDay(),
            scheduledTime = "14:00",
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
            reminderAttempts = 1,
        )
        val app = context.applicationContext as android.app.Application
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = shadowOf(nm)
        DoseScheduler.postDoseNotification(
            context = context,
            dose = dose,
            isPersian = true,
            soundType = "gentle_chime",
            alarmVolume = 0.85f,
            vibrationEnabled = true,
            defaultSnoozeMinutes = 10,
            maxAttempts = 3,
        )
        assertTrue(shadowNm.allNotifications.isNotEmpty())
        val notif = shadowNm.allNotifications.last()
        assertNotNull(notif.getLargeIcon())
        assertNotNull("Alarm notification must include fullScreenIntent so photo & details appear on screen", notif.fullScreenIntent)
        val launchedIntent = shadowOf(notif.fullScreenIntent).savedIntent
        assertEquals(com.example.reminder.AlarmAlertActivity::class.java.name, launchedIntent.component?.className)
        assertEquals(dose.id, launchedIntent.getStringExtra(DoseScheduler.EXTRA_DOSE_ID))
        tempPhoto.delete()
    }

    @Test
    fun currentMinuteSchedule_staysUpcomingAndSchedulesImmediateAlarm() = runBlocking {
        repository.ensureDefaultOwnerProfile()
        val nowTime = LocalTime.now()
        val nowTimeStr = String.format(java.util.Locale.US, "%02d:%02d", nowTime.hour, nowTime.minute)
        val today = LocalDate.now()

        val med = MedicineEntity(
            id = "med_current_min_1",
            profileId = "profile_owner_local",
            name = "Aspirin",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            frequencyType = FrequencyType.ONCE_DAILY.key,
            scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(
                listOf(ScheduleTimeDose(nowTimeStr, 1.0, "قرص"))
            ),
            startDateEpochDay = today.toEpochDay(),
            isActive = true,
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        repository.saveMedicine(med)
        repository.refreshUpcomingDosesAndSweepMissed()

        val nextDose = repository.getNextPendingDoseForMedicine(med.id)
        assertNotNull(nextDose)
        assertEquals(DoseStatus.UPCOMING.key, nextDose!!.status)
        assertFalse("Current-minute medicine save must still schedule AlarmManager alarm", shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun alarmAudioController_singletonSharesStateAndQueuesAnnouncement() {
        val first = com.example.reminder.AlarmAudioController.getInstance(context)
        val second = com.example.reminder.AlarmAudioController.getInstance(context)
        assertTrue(first === second)

        val spoken = first.speakAnnouncement(
            medicineName = "آموکسی‌سیلین",
            dosageText = "۱ کپسول",
            isPersian = true,
            volume = 0.9f,
        )
        assertTrue(spoken.contains("آموکسی‌سیلین"))
        assertEquals(spoken, second.lastAnnouncementText.value)
        first.stopAlarm()
    }

    @Test
    fun startupWithoutFirebase_doesNotCrashMediTimeViewModelOrSync() = runBlocking {
        com.google.firebase.FirebaseApp.clearInstancesForTest()
        assertTrue(com.google.firebase.FirebaseApp.getApps(context).isEmpty())

        com.example.core.firebase.configureAppCheck(context, null)
        val vm = com.example.ui.viewmodel.MediTimeViewModelFactory(context)
            .create(com.example.ui.viewmodel.MediTimeViewModel::class.java)

        assertEquals(null, vm.cloudUser.value)
        assertTrue(vm.cloudCaregiverAlerts.value.isEmpty())
        val syncResult = repository.syncWithCloudIfSignedIn()
        assertTrue(syncResult.isFailure)
    }
}
