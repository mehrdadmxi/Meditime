package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "meditime_settings")

data class AppSettings(
    val language: String = "fa", // "fa" (Persian default) or "en"
    val calendarType: String = "jalali", // "jalali" or "gregorian"
    val themeMode: String = "light", // "system", "light", "dark"
    val timeFormat24h: Boolean = true,
    val seniorMode: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val alarmSound: String = "gentle_chime", // "gentle_chime", "classic_bell", "urgent_pulse"
    val alarmVolume: Float = 0.85f,
    val repeatIntervalMinutes: Int = 10, // 5, 10, 15, 30
    val defaultSnoozeMinutes: Int = 10, // 5, 10, 15, 30
    val maxReminderAttempts: Int = 3,
    val gracePeriodMinutes: Int = 60,
    val voiceEnabled: Boolean = true,
    val voiceVolume: Float = 0.9f,
    val vibrationEnabled: Boolean = true,
    val caregiverAlertsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val appLockPin: String = "",
    val onboardingCompleted: Boolean = false,
    val activeProfileId: String = "profile_owner_local",
    val lastSyncMillis: Long = 0L,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val CALENDAR_TYPE = stringPreferencesKey("calendar_type")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TIME_FORMAT_24H = booleanPreferencesKey("time_format_24h")
        val SENIOR_MODE = booleanPreferencesKey("senior_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val ALARM_SOUND = stringPreferencesKey("alarm_sound")
        val ALARM_VOLUME = floatPreferencesKey("alarm_volume")
        val REPEAT_INTERVAL_MINUTES = intPreferencesKey("repeat_interval_minutes")
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("default_snooze_minutes")
        val MAX_REMINDER_ATTEMPTS = intPreferencesKey("max_reminder_attempts")
        val GRACE_PERIOD_MINUTES = intPreferencesKey("grace_period_minutes")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val CAREGIVER_ALERTS_ENABLED = booleanPreferencesKey("caregiver_alerts_enabled")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN = stringPreferencesKey("app_lock_pin")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val LAST_SYNC_MILLIS = stringPreferencesKey("last_sync_millis")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "fa",
            calendarType = prefs[Keys.CALENDAR_TYPE] ?: "jalali",
            themeMode = prefs[Keys.THEME_MODE] ?: "light",
            timeFormat24h = prefs[Keys.TIME_FORMAT_24H] ?: true,
            seniorMode = prefs[Keys.SENIOR_MODE] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            alarmSound = prefs[Keys.ALARM_SOUND] ?: "gentle_chime",
            alarmVolume = prefs[Keys.ALARM_VOLUME] ?: 0.85f,
            repeatIntervalMinutes = prefs[Keys.REPEAT_INTERVAL_MINUTES] ?: 10,
            defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE_MINUTES] ?: 10,
            maxReminderAttempts = prefs[Keys.MAX_REMINDER_ATTEMPTS] ?: 3,
            gracePeriodMinutes = prefs[Keys.GRACE_PERIOD_MINUTES] ?: 60,
            voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.9f,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            caregiverAlertsEnabled = prefs[Keys.CAREGIVER_ALERTS_ENABLED] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockPin = prefs[Keys.APP_LOCK_PIN] ?: "",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: "profile_owner_local",
            lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS]?.toLongOrNull() ?: 0L,
        )
    }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                language = prefs[Keys.LANGUAGE] ?: "fa",
                calendarType = prefs[Keys.CALENDAR_TYPE] ?: "jalali",
                themeMode = prefs[Keys.THEME_MODE] ?: "light",
                timeFormat24h = prefs[Keys.TIME_FORMAT_24H] ?: true,
                seniorMode = prefs[Keys.SENIOR_MODE] ?: false,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                alarmSound = prefs[Keys.ALARM_SOUND] ?: "gentle_chime",
                alarmVolume = prefs[Keys.ALARM_VOLUME] ?: 0.85f,
                repeatIntervalMinutes = prefs[Keys.REPEAT_INTERVAL_MINUTES] ?: 10,
                defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE_MINUTES] ?: 10,
                maxReminderAttempts = prefs[Keys.MAX_REMINDER_ATTEMPTS] ?: 3,
                gracePeriodMinutes = prefs[Keys.GRACE_PERIOD_MINUTES] ?: 60,
                voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
                voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.9f,
                vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
                caregiverAlertsEnabled = prefs[Keys.CAREGIVER_ALERTS_ENABLED] ?: true,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                appLockPin = prefs[Keys.APP_LOCK_PIN] ?: "",
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: "profile_owner_local",
                lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS]?.toLongOrNull() ?: 0L,
            )
            val updated = transform(current)
            prefs[Keys.LANGUAGE] = updated.language
            prefs[Keys.CALENDAR_TYPE] = updated.calendarType
            prefs[Keys.THEME_MODE] = updated.themeMode
            prefs[Keys.TIME_FORMAT_24H] = updated.timeFormat24h
            prefs[Keys.SENIOR_MODE] = updated.seniorMode
            prefs[Keys.NOTIFICATIONS_ENABLED] = updated.notificationsEnabled
            prefs[Keys.ALARM_SOUND] = updated.alarmSound
            prefs[Keys.ALARM_VOLUME] = updated.alarmVolume
            prefs[Keys.REPEAT_INTERVAL_MINUTES] = updated.repeatIntervalMinutes
            prefs[Keys.DEFAULT_SNOOZE_MINUTES] = updated.defaultSnoozeMinutes
            prefs[Keys.MAX_REMINDER_ATTEMPTS] = updated.maxReminderAttempts
            prefs[Keys.GRACE_PERIOD_MINUTES] = updated.gracePeriodMinutes
            prefs[Keys.VOICE_ENABLED] = updated.voiceEnabled
            prefs[Keys.VOICE_VOLUME] = updated.voiceVolume
            prefs[Keys.VIBRATION_ENABLED] = updated.vibrationEnabled
            prefs[Keys.CAREGIVER_ALERTS_ENABLED] = updated.caregiverAlertsEnabled
            prefs[Keys.APP_LOCK_ENABLED] = updated.appLockEnabled
            prefs[Keys.APP_LOCK_PIN] = updated.appLockPin
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            prefs[Keys.ACTIVE_PROFILE_ID] = updated.activeProfileId
            prefs[Keys.LAST_SYNC_MILLIS] = updated.lastSyncMillis.toString()
        }
    }
}
