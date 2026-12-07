package com.example.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.calendar.JalaliCalendar
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import java.io.File

object DoseScheduler {
    const val CHANNEL_REMINDERS = "meditime_reminders"
    const val CHANNEL_REMINDERS_GENTLE = "meditime_reminders_gentle_v2"
    const val CHANNEL_REMINDERS_CLASSIC = "meditime_reminders_classic_v2"
    const val CHANNEL_REMINDERS_URGENT = "meditime_reminders_urgent_v2"
    const val CHANNEL_REMINDERS_SILENT = "meditime_reminders_silent_v2"
    const val CHANNEL_CAREGIVER = "meditime_caregiver_alerts"

    const val EXTRA_DOSE_ID = "extra_dose_id"
    const val EXTRA_ACTION = "extra_action"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val ACTION_TAKEN = "com.example.ACTION_DOSE_TAKEN"
    const val ACTION_SNOOZE_10 = "com.example.ACTION_DOSE_SNOOZE_10"
    const val ACTION_SKIP = "com.example.ACTION_DOSE_SKIP"
    const val ACTION_ALARM_FIRED = "com.example.ACTION_ALARM_FIRED"

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val alarmAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val gentleChannel = NotificationChannel(
                CHANNEL_REMINDERS_GENTLE,
                "Medication Reminders (Gentle)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Gentle chime medication reminders"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 200, 300)
                setSound(AlarmAudioController.resolveRingtoneUri("gentle_chime"), alarmAttrs)
            }

            val classicChannel = NotificationChannel(
                CHANNEL_REMINDERS_CLASSIC,
                "Medication Reminders (Classic)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Classic bell medication reminders"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 200, 350)
                setSound(AlarmAudioController.resolveRingtoneUri("classic_bell"), alarmAttrs)
            }

            val urgentChannel = NotificationChannel(
                CHANNEL_REMINDERS_URGENT,
                "Medication Reminders (Urgent)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent alarm medication reminders"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 450)
                setSound(AlarmAudioController.resolveRingtoneUri("urgent_pulse"), alarmAttrs)
            }

            val silentChannel = NotificationChannel(
                CHANNEL_REMINDERS_SILENT,
                "Medication Reminders (Silent)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Visual / vibrate-only medication reminders"
                enableVibration(true)
                setSound(null, null)
            }

            val caregiverChannel = NotificationChannel(
                CHANNEL_CAREGIVER,
                "Caregiver Overdue Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications when a scheduled medication becomes overdue"
                enableVibration(true)
            }

            nm.createNotificationChannel(gentleChannel)
            nm.createNotificationChannel(classicChannel)
            nm.createNotificationChannel(urgentChannel)
            nm.createNotificationChannel(silentChannel)
            nm.createNotificationChannel(caregiverChannel)
        }
    }

    fun channelIdForSound(soundType: String, alarmVolume: Float): String {
        if (alarmVolume <= 0.02f) return CHANNEL_REMINDERS_SILENT
        return when (soundType) {
            "urgent_pulse" -> CHANNEL_REMINDERS_URGENT
            "classic_bell" -> CHANNEL_REMINDERS_CLASSIC
            else -> CHANNEL_REMINDERS_GENTLE
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        }.getOrDefault(true)
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.fromParts("package", context.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", context.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSoundSettings(context: Context) {
        val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun safeNotificationId(key: String): Int = key.hashCode() and 0x7fffffff

    fun scheduleDoseAlarm(context: Context, dose: DoseRecordEntity) {
        if (dose.status != DoseStatus.UPCOMING.key && dose.status != DoseStatus.SNOOZED.key) {
            cancelDoseAlarm(context, dose.id)
            return
        }
        val rawTrigger = dose.snoozedUntilMillis ?: dose.scheduledAtMillis
        val now = System.currentTimeMillis()
        if (rawTrigger <= now - 90_000L) return
        val triggerAt = maxOf(rawTrigger, now + 500L)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_DOSE_ID, dose.id)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            safeNotificationId(dose.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DOSE_ID, dose.id)
        }
        val showPending = PendingIntent.getActivity(
            context,
            safeNotificationId(dose.id + "_show"),
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (canScheduleExactAlarms(context)) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, showPending),
                    pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pending
                )
            }
        } catch (_: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun scheduleRepeatReminder(context: Context, doseId: String, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_DOSE_ID, doseId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            safeNotificationId(doseId + "_repeat"),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DOSE_ID, doseId)
        }
        val showPending = PendingIntent.getActivity(
            context,
            safeNotificationId(doseId + "_repeat_show"),
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canScheduleExactAlarms(context)) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, showPending),
                    pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancelDoseAlarm(context: Context, doseId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(doseId, doseId + "_repeat").forEach { key ->
            val intent = Intent(context, AlarmReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                safeNotificationId(key),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(safeNotificationId(doseId))
    }

    fun buildDoseNotification(
        context: Context,
        dose: DoseRecordEntity,
        isPersian: Boolean,
        soundType: String = "gentle_chime",
        alarmVolume: Float = 0.85f,
        vibrationEnabled: Boolean = true,
        defaultSnoozeMinutes: Int = 10,
        maxAttempts: Int = 3,
        silent: Boolean = false,
    ): Notification {
        ensureNotificationChannels(context)

        val alarmScreenIntent = AlarmAlertActivity.createIntent(context, dose.id)
        val alarmScreenPending = PendingIntent.getActivity(
            context,
            safeNotificationId(dose.id + "_fullscreen"),
            alarmScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takenIntent = Intent(context, DoseActionReceiver::class.java).apply {
            action = ACTION_TAKEN
            putExtra(EXTRA_DOSE_ID, dose.id)
        }
        val takenPending = PendingIntent.getBroadcast(
            context,
            safeNotificationId(dose.id + "_taken"),
            takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeMins = defaultSnoozeMinutes.coerceIn(5, 60)
        val snoozeIntent = Intent(context, DoseActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_10
            putExtra(EXTRA_DOSE_ID, dose.id)
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMins)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            safeNotificationId(dose.id + "_snooze"),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, DoseActionReceiver::class.java).apply {
            action = ACTION_SKIP
            putExtra(EXTRA_DOSE_ID, dose.id)
        }
        val skipPending = PendingIntent.getBroadcast(
            context,
            safeNotificationId(dose.id + "_skip"),
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amtStr = JalaliCalendar.toLocalizedDigits(dose.dosageAmount.toString().removeSuffix(".0"), isPersian)
        val attemptCur = dose.reminderAttempts.coerceAtLeast(1)
        val title = if (isPersian) "زمان مصرف دارو: ${dose.medicineName}" else "Time for ${dose.medicineName}"
        val body = if (isPersian) {
            "دوز: $amtStr ${dose.dosageUnit} • ساعت ${JalaliCalendar.toLocalizedDigits(dose.scheduledTime, true)}"
        } else {
            "Dose: $amtStr ${dose.dosageUnit} at ${dose.scheduledTime}"
        }
        val expandedText = buildString {
            append(body)
            if (!dose.instructions.isNullOrBlank()) {
                append("\n")
                append(if (isPersian) "توضیح: ${dose.instructions}" else "Note: ${dose.instructions}")
            }
            if (maxAttempts > 1) {
                append("\n")
                append(
                    if (isPersian) {
                        "یادآور ${JalaliCalendar.formatInt(attemptCur, true)} از ${JalaliCalendar.formatInt(maxAttempts, true)}"
                    } else {
                        "Reminder $attemptCur of $maxAttempts"
                    }
                )
            }
        }

        val takenLabel = if (isPersian) "مصرف شد" else "Taken"
        val snoozeLabel = if (isPersian) "${JalaliCalendar.formatInt(snoozeMins, true)} دقیقه بعد" else "Snooze ${snoozeMins}m"
        val skipLabel = if (isPersian) "رد کردن" else "Skip"

        // When ForegroundService already plays custom looped ringtone + TTS, use silent high-importance
        // channel so SystemUI still pops heads-up & fullScreenIntent without overlapping channel audio.
        val channelId = if (silent) CHANNEL_REMINDERS_SILENT else channelIdForSound(soundType, alarmVolume)
        val photoBitmap = decodeSampledBitmap(dose.medicineImagePath)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(silent)
            .setAutoCancel(!silent)
            .setContentIntent(alarmScreenPending)
            .setFullScreenIntent(alarmScreenPending, true)
            .addAction(0, takenLabel, takenPending)
            .addAction(0, snoozeLabel, snoozePending)
            .addAction(0, skipLabel, skipPending)

        if (photoBitmap != null) {
            builder
                .setLargeIcon(photoBitmap)
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(photoBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setBigContentTitle(title)
                        .setSummaryText(expandedText)
                )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
        }

        if (!vibrationEnabled || silent) {
            builder.setVibrate(longArrayOf(0L))
        }

        return builder.build()
    }

    fun postDoseNotification(
        context: Context,
        dose: DoseRecordEntity,
        isPersian: Boolean,
        soundType: String = "gentle_chime",
        alarmVolume: Float = 0.85f,
        vibrationEnabled: Boolean = true,
        defaultSnoozeMinutes: Int = 10,
        maxAttempts: Int = 3,
    ) {
        ensureNotificationChannels(context)
        if (!hasNotificationPermission(context)) return

        val notification = buildDoseNotification(
            context = context,
            dose = dose,
            isPersian = isPersian,
            soundType = soundType,
            alarmVolume = alarmVolume,
            vibrationEnabled = vibrationEnabled,
            defaultSnoozeMinutes = defaultSnoozeMinutes,
            maxAttempts = maxAttempts,
            silent = false,
        )
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(safeNotificationId(dose.id), notification)
    }

    internal fun decodeSampledBitmap(imagePath: String?, maxDim: Int = 720): Bitmap? {
        if (imagePath.isNullOrBlank()) return null
        val file = File(imagePath)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null
            var sampleSize = 1
            while ((width / sampleSize) > maxDim || (height / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun postCaregiverOverdueNotification(
        context: Context,
        alertId: String,
        profileName: String,
        medicineName: String,
        isPersian: Boolean,
    ) {
        ensureNotificationChannels(context)
        if (!hasNotificationPermission(context)) return

        val title = if (isPersian) "هشدار مراقب: نوبت مصرف عقب‌افتاده" else "Caregiver Alert: Overdue Dose"
        val body = if (isPersian) {
            "$profileName هنوز داروی $medicineName را ثبت نکرده است."
        } else {
            "$profileName has not confirmed $medicineName yet."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_CAREGIVER)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(safeNotificationId(alertId), notification)
    }
}
