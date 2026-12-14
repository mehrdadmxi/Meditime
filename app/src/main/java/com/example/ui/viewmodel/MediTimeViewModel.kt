package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.auth.authStateFlow
import com.example.core.calendar.JalaliCalendar
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.MediTimeDatabase
import com.example.data.local.MedicineEntity
import com.example.data.local.ReminderEventEntity
import com.example.data.local.SettingsRepository
import com.example.data.remote.CloudCaregiverAlert
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.local.FrequencyType
import com.example.data.repository.MediTimeRepository
import com.example.reminder.AlarmAlertService
import com.example.reminder.AlarmAudioController
import com.example.reminder.DoseScheduler
import com.example.report.PdfReportGenerator
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

sealed interface CloudSyncUiState {
    data object Idle : CloudSyncUiState
    data object Syncing : CloudSyncUiState
    data class Success(val syncedItems: Int, val timestampMillis: Long) : CloudSyncUiState
    data class Error(val message: String) : CloudSyncUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MediTimeViewModel(
    private val appContext: Context,
    private val repository: MediTimeRepository,
    private val settingsRepository: SettingsRepository,
    val audioController: AlarmAudioController,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    val profiles: StateFlow<List<FamilyProfileEntity>> = repository.allProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeProfile: StateFlow<FamilyProfileEntity?> = combine(profiles, settings) { list, s ->
        list.firstOrNull { it.id == s.activeProfileId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val allMedicines: StateFlow<List<MedicineEntity>> = repository.allMedicines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeMedicines: StateFlow<List<MedicineEntity>> = settings
        .flatMapLatest { s -> repository.observeMedicinesForProfile(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _currentEpochDay = MutableStateFlow(LocalDate.now().toEpochDay())

    val todayDoses: StateFlow<List<DoseRecordEntity>> = combine(settings, _currentEpochDay) { s, day ->
        s.activeProfileId to day
    }.flatMapLatest { (profileId, day) ->
        repository.observeDosesForProfileOnDate(profileId, day)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allTodayDoses: StateFlow<List<DoseRecordEntity>> = _currentEpochDay
        .flatMapLatest { day -> repository.observeAllDosesOnDate(day) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedScheduleDate = MutableStateFlow(LocalDate.now())
    val selectedScheduleDate: StateFlow<LocalDate> = _selectedScheduleDate.asStateFlow()

    val scheduleDoses: StateFlow<List<DoseRecordEntity>> = combine(settings, _selectedScheduleDate) { s, date ->
        s.activeProfileId to date.toEpochDay()
    }.flatMapLatest { (profileId, epochDay) ->
        repository.observeDosesForProfileOnDate(profileId, epochDay)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _historyRange = MutableStateFlow(Pair(LocalDate.now().minusDays(6), LocalDate.now()))
    val historyRange: StateFlow<Pair<LocalDate, LocalDate>> = _historyRange.asStateFlow()

    val historyDoses: StateFlow<List<DoseRecordEntity>> = combine(settings, _historyRange) { s, range ->
        Triple(s.activeProfileId, range.first.toEpochDay(), range.second.toEpochDay())
    }.flatMapLatest { (profileId, startDay, endDay) ->
        repository.observeDosesInRange(profileId, startDay, endDay)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val caregiverAlerts: StateFlow<List<ReminderEventEntity>> = repository.caregiverAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentEvents: StateFlow<List<ReminderEventEntity>> = repository.recentEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val firebaseReady: Boolean =
        runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)

    val cloudUser: StateFlow<FirebaseUser?> = if (firebaseReady) {
        Firebase.auth.authStateFlow()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                runCatching { Firebase.auth.currentUser }.getOrNull()
            )
    } else {
        MutableStateFlow(null)
    }

    // Strictly auth-gated Firestore observation: never queries Firestore while cloudUser == null!
    val cloudCaregiverAlerts: StateFlow<List<CloudCaregiverAlert>> = cloudUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(emptyList())
            } else {
                FirestoreSyncRepository(appContext).observeCaregiverAlerts()
                    .catch { e ->
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Cloud caregiver alerts stream error", e)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _cloudSyncState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.Idle)
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val _isOnline = MutableStateFlow(checkOnlineNow())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.refreshUpcomingDosesAndSweepMissed()
            val s = settingsRepository.currentSettings()
            if (s.appLockEnabled && s.appLockPin.isNotBlank()) {
                _isAppLocked.value = true
            }
        }
        registerNetworkCallback()
    }

    private fun checkOnlineNow(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnline.value = true
                }

                override fun onLost(network: Network) {
                    _isOnline.value = checkOnlineNow()
                }
            })
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = pin == settings.value.appLockPin
        if (ok) _isAppLocked.value = false
        return ok
    }

    fun lockNowIfEnabled() {
        if (settings.value.appLockEnabled && settings.value.appLockPin.isNotBlank()) {
            _isAppLocked.value = true
        }
    }

    val isAlarmPlaying: StateFlow<Boolean> = audioController.isAlarmPlaying

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val beforeNotif = settings.value.notificationsEnabled
            settingsRepository.update(transform)
            val afterNotif = settingsRepository.currentSettings().notificationsEnabled
            if (beforeNotif != afterNotif) {
                if (!afterNotif) {
                    AlarmAlertService.stop(appContext)
                    audioController.stopAlarm()
                }
                repository.syncAlarmSchedulesWithSettings()
            }
        }
    }

    fun setActiveProfile(profileId: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(activeProfileId = profileId) }
            repository.refreshUpcomingDosesAndSweepMissed()
        }
    }

    fun onAppForegrounded() {
        val today = LocalDate.now().toEpochDay()
        if (_currentEpochDay.value != today) {
            _currentEpochDay.value = today
        }
        viewModelScope.launch {
            repository.refreshUpcomingDosesAndSweepMissed()
        }
    }

    fun selectScheduleDate(date: LocalDate) {
        _selectedScheduleDate.value = date
    }

    fun setHistoryRange(start: LocalDate, end: LocalDate) {
        _historyRange.value = start to end
    }

    fun observeMedicine(medicineId: String) = repository.observeMedicineById(medicineId)

    fun observeDosesForMedicine(medicineId: String) = repository.observeDosesForMedicine(medicineId)

    fun observeDose(doseId: String) = repository.observeDoseById(doseId)

    fun saveMedicine(medicine: MedicineEntity, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveMedicine(medicine)
            repository.refreshUpcomingDosesAndSweepMissed()
            val s = settings.value
            val isFa = s.language == "fa"
            if (medicine.isActive && medicine.frequencyType != FrequencyType.AS_NEEDED.key) {
                val notifPermOk = DoseScheduler.hasNotificationPermission(appContext)
                if (!s.notificationsEnabled || !notifPermOk) {
                    _toastEvents.tryEmit(
                        if (isFa) {
                            "دارو ذخیره شد، اما مجوز اعلان یا یادآور غیرفعال است"
                        } else {
                            "Medicine saved, but notifications are disabled"
                        }
                    )
                } else {
                    val nextDose = repository.getNextPendingDoseForMedicine(medicine.id)
                    if (nextDose != null) {
                        val timeTxt = JalaliCalendar.formatTime(nextDose.scheduledTime, s.timeFormat24h, isFa)
                        _toastEvents.tryEmit(
                            if (isFa) {
                                "دارو ذخیره و زنگ برای ساعت $timeTxt تنظیم شد"
                            } else {
                                "Medicine saved; alarm set for $timeTxt"
                            }
                        )
                    } else {
                        _toastEvents.tryEmit(if (isFa) "دارو ذخیره شد" else "Medicine saved")
                    }
                }
            } else {
                _toastEvents.tryEmit(if (isFa) "دارو ذخیره شد" else "Medicine saved")
            }
            onComplete()
        }
    }

    fun toggleMedicineActive(medicineId: String) {
        viewModelScope.launch {
            repository.toggleMedicineActive(medicineId)
        }
    }

    fun deleteMedicine(medicineId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteMedicine(medicineId)
            onComplete()
        }
    }

    fun restockMedicine(medicineId: String, amount: Double) {
        viewModelScope.launch {
            repository.restockMedicine(medicineId, amount)
        }
    }

    fun confirmDoseTaken(doseId: String) {
        viewModelScope.launch {
            AlarmAlertService.stop(appContext)
            audioController.stopAlarm()
            repository.confirmDoseTaken(doseId)
        }
    }

    fun recordAsNeededDose(medicine: MedicineEntity) {
        viewModelScope.launch {
            repository.recordAsNeededDose(medicine)
            val isFa = settings.value.language == "fa"
            _toastEvents.tryEmit(if (isFa) "مصرف دارو ثبت شد" else "Intake recorded")
        }
    }

    fun snoozeDose(doseId: String, minutes: Int) {
        viewModelScope.launch {
            AlarmAlertService.stop(appContext)
            audioController.stopAlarm()
            repository.snoozeDose(doseId, minutes)
        }
    }

    fun skipDose(doseId: String) {
        viewModelScope.launch {
            AlarmAlertService.stop(appContext)
            audioController.stopAlarm()
            repository.skipDose(doseId)
        }
    }

    fun correctDoseStatus(doseId: String, newStatus: DoseStatus, note: String) {
        viewModelScope.launch {
            repository.manuallyCorrectDoseStatus(doseId, newStatus, note)
        }
    }

    fun saveFamilyProfile(profile: FamilyProfileEntity) {
        viewModelScope.launch {
            repository.saveFamilyProfile(profile)
        }
    }

    fun deleteFamilyProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteFamilyProfile(profileId)
        }
    }

    suspend fun savePickedImage(uri: Uri, prefix: String): String? =
        repository.saveLocalImageFromUri(uri, prefix)

    suspend fun saveCapturedBitmap(bitmap: Bitmap, prefix: String): String =
        repository.saveBitmapLocally(bitmap, prefix)

    fun seedDemoData() {
        viewModelScope.launch {
            val s = settings.value
            repository.seedDemoData(s.activeProfileId, s.language == "fa")
            _toastEvents.tryEmit(if (s.language == "fa") "داده‌های آزمایشی اضافه شد" else "Demo data added")
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            repository.clearDemoData()
            val isFa = settings.value.language == "fa"
            _toastEvents.tryEmit(if (isFa) "داده‌های آزمایشی حذف شد" else "Demo data deleted")
        }
    }

    fun previewAlarmSound(soundType: String) {
        val s = settings.value
        audioController.previewSound(
            soundType = soundType,
            volume = s.alarmVolume,
            vibrate = s.vibrationEnabled,
        )
    }

    fun speakDose(dose: DoseRecordEntity) {
        val s = settings.value
        val isFa = s.language == "fa"
        val dosageText = "${JalaliCalendar.toLocalizedDigits(dose.dosageAmount.toString().removeSuffix(".0"), isFa)} ${dose.dosageUnit}"
        audioController.speakAnnouncement(
            medicineName = dose.medicineName,
            dosageText = dosageText,
            isPersian = isFa,
            volume = s.voiceVolume,
            speechRate = if (s.seniorMode) 0.88f else 1.0f,
        )
    }

    fun triggerAlarmAndVoiceForDose(dose: DoseRecordEntity) {
        if (audioController.isAlarmPlaying.value) return
        val s = settings.value
        audioController.startAlarm(
            soundType = s.alarmSound,
            volume = s.alarmVolume,
            vibrate = s.vibrationEnabled,
        )
        if (s.voiceEnabled) {
            speakDose(dose)
        }
    }

    fun testAlarmAndVoice() {
        val s = settings.value
        val isFa = s.language == "fa"
        audioController.startAlarm(
            soundType = s.alarmSound,
            volume = s.alarmVolume,
            vibrate = s.vibrationEnabled,
        )
        if (s.voiceEnabled) {
            audioController.speakAnnouncement(
                medicineName = if (isFa) "متفورمین" else "Metformin",
                dosageText = if (isFa) "یک عدد قرص" else "one tablet",
                isPersian = isFa,
                volume = s.voiceVolume,
                speechRate = if (s.seniorMode) 0.88f else 1.0f,
            )
        }
        val sampleWithPhoto = activeMedicines.value.firstOrNull {
            !it.imagePath.isNullOrBlank() && File(it.imagePath).exists()
        }
        val demoDose = DoseRecordEntity(
            id = "test_dose_${System.currentTimeMillis()}",
            medicineId = sampleWithPhoto?.id ?: "test",
            profileId = s.activeProfileId,
            medicineName = sampleWithPhoto?.name ?: (if (isFa) "تست زنگ متفورمین" else "Test Reminder (Metformin)"),
            medicineType = sampleWithPhoto?.type ?: "TABLET",
            medicineImagePath = sampleWithPhoto?.imagePath,
            dosageAmount = sampleWithPhoto?.dosageAmount ?: 1.0,
            dosageUnit = sampleWithPhoto?.dosageUnit ?: (if (isFa) "قرص" else "tablet"),
            scheduledDateEpochDay = LocalDate.now().toEpochDay(),
            scheduledTime = "12:00",
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
            reminderAttempts = 1,
        )
        DoseScheduler.postDoseNotification(
            context = appContext,
            dose = demoDose,
            isPersian = isFa,
            soundType = s.alarmSound,
            alarmVolume = s.alarmVolume,
            vibrationEnabled = s.vibrationEnabled,
            defaultSnoozeMinutes = s.defaultSnoozeMinutes,
            maxAttempts = s.maxReminderAttempts,
        )
        _toastEvents.tryEmit(
            if (isFa) "زنگ و اعلان آزمایشی فعال شد" else "Test alarm and notification triggered"
        )
    }

    fun stopActiveAlarm() {
        AlarmAlertService.stop(appContext)
        audioController.stopAlarm()
    }

    suspend fun generatePdfReport(): File = withContext(Dispatchers.IO) {
        val s = settings.value
        val profile = activeProfile.value
        val range = _historyRange.value
        PdfReportGenerator.generateMedicationReportPdf(
            context = appContext,
            profileName = profile?.name ?: "MediTime User",
            startDate = range.first,
            endDate = range.second,
            medicines = activeMedicines.value,
            doses = historyDoses.value,
            calendarType = s.calendarType,
            isPersian = s.language == "fa",
            is24h = s.timeFormat24h,
        )
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(raw: String) {
        viewModelScope.launch {
            val isFa = settings.value.language == "fa"
            repository.importBackupJson(raw).fold(
                onSuccess = { count ->
                    repository.refreshUpcomingDosesAndSweepMissed()
                    _toastEvents.tryEmit(if (isFa) "$count رکورد بازیابی شد" else "Imported $count records")
                },
                onFailure = { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Import failed")
                }
            )
        }
    }

    fun deleteAllPersonalData() {
        viewModelScope.launch {
            repository.deleteAllPersonalData()
            val isFa = settings.value.language == "fa"
            _toastEvents.tryEmit(if (isFa) "تمام داده‌های شخصی حذف شد" else "All personal data deleted")
        }
    }

    fun syncWithCloud() {
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing
            repository.syncWithCloudIfSignedIn().fold(
                onSuccess = { count ->
                    _cloudSyncState.value = CloudSyncUiState.Success(count, System.currentTimeMillis())
                },
                onFailure = { err ->
                    _cloudSyncState.value = CloudSyncUiState.Error(err.localizedMessage ?: "Sync failed")
                }
            )
        }
    }

    fun acknowledgeCloudAlert(alertId: String) {
        if (!firebaseReady) return
        viewModelScope.launch {
            runCatching { FirestoreSyncRepository(appContext).acknowledgeCaregiverAlert(alertId) }
        }
    }

    fun createNewMedicineId(): String = "med_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    fun createNewProfileId(): String = "prof_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    override fun onCleared() {
        super.onCleared()
        // Shared singleton audioController outlives ViewModel so foreground alarm service keeps playing
    }

    private companion object {
        const val TAG = "MediTimeViewModel"
    }
}

class MediTimeViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val appCtx = context.applicationContext
        val db = MediTimeDatabase.getInstance(appCtx)
        val settingsRepo = SettingsRepository(appCtx)
        val repo = MediTimeRepository(appCtx, db.mediTimeDao(), settingsRepo)
        val audioController = AlarmAudioController.getInstance(appCtx)
        return MediTimeViewModel(appCtx, repo, settingsRepo, audioController) as T
    }
}
