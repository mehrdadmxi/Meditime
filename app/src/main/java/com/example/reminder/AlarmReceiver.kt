package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.local.DoseStatus
import com.example.data.local.MediTimeDatabase
import com.example.data.local.ReminderEventEntity
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudCaregiverAlert
import com.example.data.remote.FirestoreSyncRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val doseId = intent.getStringExtra(DoseScheduler.EXTRA_DOSE_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = MediTimeDatabase.getInstance(context)
                val dao = db.mediTimeDao()
                val settings = SettingsRepository(context).currentSettings()
                val dose = dao.getDoseById(doseId) ?: return@launch

                if (dose.status == DoseStatus.TAKEN.key || dose.status == DoseStatus.SKIPPED.key || dose.status == DoseStatus.MISSED.key) {
                    return@launch
                }

                val medicine = dao.getMedicineById(dose.medicineId)
                val resolvedImagePath = dose.medicineImagePath?.takeIf { it.isNotBlank() }
                    ?: medicine?.imagePath?.takeIf { it.isNotBlank() }

                val attempts = dose.reminderAttempts + 1
                val updated = dose.copy(
                    status = DoseStatus.DUE_NOW.key,
                    medicineImagePath = resolvedImagePath,
                    reminderAttempts = attempts,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.upsertDose(updated)

                dao.insertReminderEvent(
                    ReminderEventEntity(
                        id = UUID.randomUUID().toString(),
                        doseId = dose.id,
                        medicineId = dose.medicineId,
                        profileId = dose.profileId,
                        medicineName = dose.medicineName,
                        scheduledAtMillis = dose.scheduledAtMillis,
                        triggeredAtMillis = System.currentTimeMillis(),
                        status = "FIRED",
                        message = "Reminder #$attempts fired for ${dose.medicineName}",
                    )
                )

                if (settings.notificationsEnabled) {
                    val isFa = settings.language == "fa"
                    val startedForeground = runCatching {
                        ContextCompat.startForegroundService(
                            context,
                            AlarmAlertService.startIntent(
                                context = context,
                                dose = updated,
                                isPersian = isFa,
                                defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                                maxAttempts = settings.maxReminderAttempts,
                            )
                        )
                    }.isSuccess

                    if (!startedForeground) {
                        if (settings.vibrationEnabled) {
                            AlarmAudioController.triggerVibration(
                                context = context,
                                urgent = settings.alarmSound == "urgent_pulse",
                            )
                        }
                        DoseScheduler.postDoseNotification(
                            context = context,
                            dose = updated,
                            isPersian = isFa,
                            soundType = settings.alarmSound,
                            alarmVolume = settings.alarmVolume,
                            vibrationEnabled = settings.vibrationEnabled,
                            defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                            maxAttempts = settings.maxReminderAttempts,
                        )
                        if (!AlarmUiVisibilityTracker.isMainActivityResumed) {
                            runCatching {
                                context.startActivity(AlarmAlertActivity.createIntent(context, updated.id))
                            }
                        }
                    }
                    context.sendBroadcast(
                        Intent(DoseScheduler.ACTION_ALARM_FIRED).apply {
                            setPackage(context.packageName)
                            putExtra(DoseScheduler.EXTRA_DOSE_ID, updated.id)
                        }
                    )
                }

                if (attempts < settings.maxReminderAttempts) {
                    DoseScheduler.scheduleRepeatReminder(context, dose.id, settings.repeatIntervalMinutes)
                } else if (settings.caregiverAlertsEnabled) {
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
                                triggeredAtMillis = System.currentTimeMillis(),
                                status = "OVERDUE_CAREGIVER_ALERT",
                                message = "${profile.name}: ${dose.medicineName} (${dose.scheduledTime})",
                            )
                        )
                        DoseScheduler.postCaregiverOverdueNotification(
                            context = context,
                            alertId = alertId,
                            profileName = profile.name,
                            medicineName = dose.medicineName,
                            isPersian = settings.language == "fa",
                        )
                        val uid = if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                            Firebase.auth.currentUser?.uid
                        } else null
                        if (uid != null) {
                            runCatching {
                                FirestoreSyncRepository(context).createCaregiverAlert(
                                    alertId = alertId,
                                    alert = CloudCaregiverAlert(
                                        userId = uid,
                                        profileId = profile.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128),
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
            } finally {
                pendingResult.finish()
            }
        }
    }
}
