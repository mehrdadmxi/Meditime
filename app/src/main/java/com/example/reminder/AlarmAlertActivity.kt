package com.example.reminder

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.core.i18n.stringsFor
import com.example.data.local.AppSettings
import com.example.data.local.DoseStatus
import com.example.data.local.MediTimeDatabase
import com.example.data.local.SettingsRepository
import com.example.data.repository.MediTimeRepository
import com.example.ui.screens.ReminderAlarmScreen
import com.example.ui.theme.MediThemeExtras
import com.example.ui.theme.MediTimeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object AlarmUiVisibilityTracker {
    @Volatile
    var isMainActivityResumed: Boolean = false
}

class AlarmAlertActivity : ComponentActivity() {

    private val currentDoseId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge()

        val initialDoseId = intent?.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)
        if (initialDoseId.isNullOrBlank()) {
            finish()
            return
        }
        currentDoseId.value = initialDoseId

        val appCtx = applicationContext
        val db = MediTimeDatabase.getInstance(appCtx)
        val dao = db.mediTimeDao()
        val settingsRepo = SettingsRepository(appCtx)
        val repository = MediTimeRepository(appCtx, dao, settingsRepo)
        val audioController = AlarmAudioController.getInstance(appCtx)

        setContent {
            val activeDoseId by currentDoseId.collectAsStateWithLifecycle()
            val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dose by remember(activeDoseId) {
                dao.observeDoseById(activeDoseId.orEmpty())
            }.collectAsStateWithLifecycle(initialValue = null)
            val linkedMedicine by remember(dose?.medicineId) {
                dao.observeMedicineById(dose?.medicineId.orEmpty())
            }.collectAsStateWithLifecycle(initialValue = null)

            val isAlarmPlaying by audioController.isAlarmPlaying.collectAsStateWithLifecycle()
            val ttsSupported by audioController.ttsSupported.collectAsStateWithLifecycle()
            val lastAnnouncement by audioController.lastAnnouncementText.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            val isPersian = settings.language == "fa"
            val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
            val strings = remember(isPersian) { stringsFor(isPersian) }

            LaunchedEffect(dose?.status) {
                val st = dose?.status
                if (st == DoseStatus.TAKEN.key || st == DoseStatus.SKIPPED.key || st == DoseStatus.SNOOZED.key) {
                    AlarmAlertService.stop(appCtx)
                    audioController.stopAlarm()
                    finish()
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirection,
                LocalAppStrings provides strings
            ) {
                MediTimeTheme(
                    themeMode = settings.themeMode,
                    isPersian = isPersian,
                    seniorMode = settings.seniorMode
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MediThemeExtras.screenBackgroundBrush)
                    ) {
                        ReminderAlarmScreen(
                            settings = settings,
                            dose = dose,
                            ttsSupported = ttsSupported,
                            lastAnnouncementText = lastAnnouncement,
                            onStartAlarmAndVoice = { targetDose ->
                                if (!audioController.isAlarmPlaying.value) {
                                    audioController.startAlarm(
                                        soundType = settings.alarmSound,
                                        volume = settings.alarmVolume,
                                        vibrate = settings.vibrationEnabled,
                                    )
                                    if (settings.voiceEnabled) {
                                        val amt = JalaliCalendar.toLocalizedDigits(
                                            targetDose.dosageAmount.toString().removeSuffix(".0"),
                                            isPersian
                                        )
                                        audioController.speakAnnouncement(
                                            medicineName = targetDose.medicineName,
                                            dosageText = "$amt ${targetDose.dosageUnit}",
                                            isPersian = isPersian,
                                            volume = settings.voiceVolume,
                                            speechRate = if (settings.seniorMode) 0.88f else 1.0f,
                                        )
                                    }
                                }
                            },
                            onStopAlarm = {
                                AlarmAlertService.stop(appCtx)
                                audioController.stopAlarm()
                            },
                            onReplayVoice = { targetDose ->
                                val amt = JalaliCalendar.toLocalizedDigits(
                                    targetDose.dosageAmount.toString().removeSuffix(".0"),
                                    isPersian
                                )
                                audioController.speakAnnouncement(
                                    medicineName = targetDose.medicineName,
                                    dosageText = "$amt ${targetDose.dosageUnit}",
                                    isPersian = isPersian,
                                    volume = settings.voiceVolume,
                                    speechRate = if (settings.seniorMode) 0.88f else 1.0f,
                                )
                            },
                            onConfirmTaken = { id ->
                                scope.launch {
                                    AlarmAlertService.stop(appCtx)
                                    audioController.stopAlarm()
                                    repository.confirmDoseTaken(id)
                                    finish()
                                }
                            },
                            onSnooze10 = { id ->
                                scope.launch {
                                    AlarmAlertService.stop(appCtx)
                                    audioController.stopAlarm()
                                    repository.snoozeDose(id, 10)
                                    finish()
                                }
                            },
                            onSnooze30 = { id ->
                                scope.launch {
                                    AlarmAlertService.stop(appCtx)
                                    audioController.stopAlarm()
                                    repository.snoozeDose(id, 30)
                                    finish()
                                }
                            },
                            onSkip = { id ->
                                scope.launch {
                                    AlarmAlertService.stop(appCtx)
                                    audioController.stopAlarm()
                                    repository.skipDose(id)
                                    finish()
                                }
                            },
                            onBack = {
                                AlarmAlertService.stop(appCtx)
                                audioController.stopAlarm()
                                finish()
                            },
                            isAlarmPlaying = isAlarmPlaying,
                            fallbackImagePath = linkedMedicine?.imagePath,
                            stopAudioOnDispose = false,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val doseId = intent.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)
        if (!doseId.isNullOrBlank()) {
            currentDoseId.value = doseId
        }
    }

    companion object {
        fun createIntent(context: Context, doseId: String): Intent =
            Intent(context, AlarmAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(DoseScheduler.EXTRA_DOSE_ID, doseId)
            }
    }
}
