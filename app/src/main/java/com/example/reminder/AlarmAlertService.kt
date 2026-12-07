package com.example.reminder

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.core.calendar.JalaliCalendar
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.MediTimeDatabase
import com.example.data.local.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlarmAlertService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmAndService(removeNotification = true)
            return START_NOT_STICKY
        }

        val doseId = intent?.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)
        if (doseId.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val passedName = intent.getStringExtra(EXTRA_MED_NAME).orEmpty().ifBlank { "MediTime" }
        val passedUnit = intent.getStringExtra(EXTRA_MED_UNIT).orEmpty()
        val passedAmount = intent.getDoubleExtra(EXTRA_MED_AMOUNT, 1.0)
        val passedTime = intent.getStringExtra(EXTRA_SCHEDULED_TIME).orEmpty().ifBlank { "08:00" }
        val passedImage = intent.getStringExtra(EXTRA_IMAGE_PATH)
        val passedInstructions = intent.getStringExtra(EXTRA_INSTRUCTIONS)
        val passedAttempts = intent.getIntExtra(EXTRA_ATTEMPTS, 1)
        val passedIsPersian = intent.getBooleanExtra(EXTRA_IS_PERSIAN, true)
        val passedSnoozeMins = intent.getIntExtra(EXTRA_SNOOZE_MINS, 10)
        val passedMaxAttempts = intent.getIntExtra(EXTRA_MAX_ATTEMPTS, 3)

        val previewDose = DoseRecordEntity(
            id = doseId,
            medicineId = "",
            profileId = "",
            medicineName = passedName,
            medicineType = "TABLET",
            medicineImagePath = passedImage,
            dosageAmount = passedAmount,
            dosageUnit = passedUnit,
            instructions = passedInstructions,
            scheduledDateEpochDay = 0L,
            scheduledTime = passedTime,
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
            reminderAttempts = passedAttempts,
        )
        DoseScheduler.ensureNotificationChannels(this)
        val initialNotif = DoseScheduler.buildDoseNotification(
            context = this,
            dose = previewDose,
            isPersian = passedIsPersian,
            defaultSnoozeMinutes = passedSnoozeMins,
            maxAttempts = passedMaxAttempts,
            silent = true,
        )
        val notifId = DoseScheduler.safeNotificationId(doseId)
        startForegroundCompat(notifId, initialNotif)

        watchJob?.cancel()
        watchJob = serviceScope.launch {
            val appCtx = applicationContext
            val dao = MediTimeDatabase.getInstance(appCtx).mediTimeDao()
            val settings = SettingsRepository(appCtx).currentSettings()
            val dbDose = dao.getDoseById(doseId)
            if (dbDose == null ||
                dbDose.status == DoseStatus.TAKEN.key ||
                dbDose.status == DoseStatus.SKIPPED.key ||
                dbDose.status == DoseStatus.MISSED.key ||
                !settings.notificationsEnabled
            ) {
                stopAlarmAndService(removeNotification = true)
                return@launch
            }

            val linkedMed = dao.getMedicineById(dbDose.medicineId)
            val resolvedDose = dbDose.copy(
                medicineImagePath = dbDose.medicineImagePath?.takeIf { it.isNotBlank() }
                    ?: linkedMed?.imagePath?.takeIf { it.isNotBlank() }
            )

            val isFa = settings.language == "fa"
            if (resolvedDose.medicineImagePath != passedImage) {
                val richNotif = DoseScheduler.buildDoseNotification(
                    context = appCtx,
                    dose = resolvedDose,
                    isPersian = isFa,
                    soundType = settings.alarmSound,
                    alarmVolume = settings.alarmVolume,
                    vibrationEnabled = settings.vibrationEnabled,
                    defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                    maxAttempts = settings.maxReminderAttempts,
                    silent = true,
                )
                startForegroundCompat(DoseScheduler.safeNotificationId(resolvedDose.id), richNotif)
            }

            // Launch full-screen alarm UI when app UI is not currently in foreground
            if (!AlarmUiVisibilityTracker.isMainActivityResumed) {
                runCatching {
                    appCtx.startActivity(AlarmAlertActivity.createIntent(appCtx, resolvedDose.id))
                }
            }

            val audio = AlarmAudioController.getInstance(appCtx)
            audio.startAlarm(
                soundType = settings.alarmSound,
                volume = settings.alarmVolume,
                vibrate = settings.vibrationEnabled,
                autoStopMs = ALARM_RING_DURATION_MS,
                loopingAllowed = true,
            )
            if (settings.voiceEnabled) {
                val amtStr = JalaliCalendar.toLocalizedDigits(
                    resolvedDose.dosageAmount.toString().removeSuffix(".0"),
                    isFa
                )
                audio.speakAnnouncement(
                    medicineName = resolvedDose.medicineName,
                    dosageText = "$amtStr ${resolvedDose.dosageUnit}",
                    isPersian = isFa,
                    volume = settings.voiceVolume,
                    speechRate = if (settings.seniorMode) 0.88f else 1.0f,
                )
            }

            delay(1500L)
            while (audio.isAlarmPlaying.value) {
                delay(500L)
            }
            // Keep non-ongoing notification visible in tray with medicine photo after alarm ring finishes
            val trayNotif = DoseScheduler.buildDoseNotification(
                context = appCtx,
                dose = resolvedDose,
                isPersian = isFa,
                soundType = settings.alarmSound,
                alarmVolume = settings.alarmVolume,
                vibrationEnabled = settings.vibrationEnabled,
                defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                maxAttempts = settings.maxReminderAttempts,
                silent = false,
            )
            stopAlarmAndService(removeNotification = false)
            if (DoseScheduler.hasNotificationPermission(appCtx)) {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(DoseScheduler.safeNotificationId(resolvedDose.id), trayNotif)
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notificationId: Int, notification: android.app.Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, notificationId, notification, type)
    }

    private fun stopAlarmAndService(removeNotification: Boolean) {
        watchJob?.cancel()
        AlarmAudioController.getInstance(applicationContext).stopAlarm()
        val detachFlags = if (removeNotification) {
            ServiceCompat.STOP_FOREGROUND_REMOVE
        } else {
            ServiceCompat.STOP_FOREGROUND_DETACH
        }
        ServiceCompat.stopForeground(this, detachFlags)
        stopSelf()
    }

    override fun onDestroy() {
        watchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.example.ACTION_STOP_ALARM_SERVICE"
        private const val EXTRA_MED_NAME = "extra_med_name"
        private const val EXTRA_MED_AMOUNT = "extra_med_amount"
        private const val EXTRA_MED_UNIT = "extra_med_unit"
        private const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"
        private const val EXTRA_IMAGE_PATH = "extra_image_path"
        private const val EXTRA_INSTRUCTIONS = "extra_instructions"
        private const val EXTRA_ATTEMPTS = "extra_attempts"
        private const val EXTRA_IS_PERSIAN = "extra_is_persian"
        private const val EXTRA_SNOOZE_MINS = "extra_snooze_mins"
        private const val EXTRA_MAX_ATTEMPTS = "extra_max_attempts"
        private const val ALARM_RING_DURATION_MS = 45_000L

        fun startIntent(
            context: Context,
            dose: DoseRecordEntity,
            isPersian: Boolean = true,
            defaultSnoozeMinutes: Int = 10,
            maxAttempts: Int = 3,
        ): Intent = Intent(context, AlarmAlertService::class.java).apply {
            putExtra(DoseScheduler.EXTRA_DOSE_ID, dose.id)
            putExtra(EXTRA_MED_NAME, dose.medicineName)
            putExtra(EXTRA_MED_AMOUNT, dose.dosageAmount)
            putExtra(EXTRA_MED_UNIT, dose.dosageUnit)
            putExtra(EXTRA_SCHEDULED_TIME, dose.scheduledTime)
            putExtra(EXTRA_IMAGE_PATH, dose.medicineImagePath)
            putExtra(EXTRA_INSTRUCTIONS, dose.instructions)
            putExtra(EXTRA_ATTEMPTS, dose.reminderAttempts)
            putExtra(EXTRA_IS_PERSIAN, isPersian)
            putExtra(EXTRA_SNOOZE_MINS, defaultSnoozeMinutes)
            putExtra(EXTRA_MAX_ATTEMPTS, maxAttempts)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, AlarmAlertService::class.java))
            }
        }
    }
}
