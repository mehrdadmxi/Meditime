package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.core.i18n.LocalAppStrings
import com.example.core.i18n.stringsFor
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.FamilyRole
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.data.remote.CloudCaregiverAlert
import com.example.ui.screens.AddEditMedicineScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ReminderAlarmScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MediTimeTheme
import com.example.ui.viewmodel.CloudSyncUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediTimeUiCujTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stage1_onboarding_walksAllStepsAndSelectsLanguageAndSeniorMode() {
        var settingsState by mutableStateOf(AppSettings())
        var addFirstCalled = false

        composeRule.setContent {
            val isFa = settingsState.language == "fa"
            CompositionLocalProvider(LocalAppStrings provides stringsFor(isFa)) {
                MediTimeTheme(isPersian = isFa, seniorMode = settingsState.seniorMode) {
                    OnboardingScreen(
                        settings = settingsState,
                        onUpdateSettings = { transform -> settingsState = transform(settingsState) },
                        onAddFirstMedicine = { addFirstCalled = true },
                        onLoadDemoAndFinish = {},
                        onFinish = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Step 1 -> Step 2 (Language)
        composeRule.onNodeWithTag("onboarding_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_lang_en").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("en", settingsState.language)
        assertEquals("gregorian", settingsState.calendarType)

        // Step 2 -> Step 3 (Senior Mode)
        composeRule.onNodeWithTag("onboarding_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_mode_senior").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(settingsState.seniorMode)

        // Step 3 -> 4 -> 5 -> 6 -> Add First Medicine
        composeRule.onNodeWithTag("onboarding_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_add_first_med").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(addFirstCalled)
    }

    @Test
    fun stage2_homeDashboard_togglesStandardAndSeniorModeAndConfirmsDose() {
        var settingsState by mutableStateOf(AppSettings(language = "fa", seniorMode = false))
        var confirmedDoseId: String? = null
        val sampleDose = DoseRecordEntity(
            id = "dose_home_1",
            medicineId = "med_1",
            profileId = "profile_owner_local",
            medicineName = "متفورمین",
            medicineType = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            scheduledDateEpochDay = LocalDate.now().toEpochDay(),
            scheduledTime = "08:00",
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
        )

        composeRule.setContent {
            val isFa = settingsState.language == "fa"
            CompositionLocalProvider(LocalAppStrings provides stringsFor(isFa)) {
                MediTimeTheme(isPersian = isFa, seniorMode = settingsState.seniorMode) {
                    HomeScreen(
                        settings = settingsState,
                        activeProfile = FamilyProfileEntity("profile_owner_local", "سارا"),
                        todayDoses = listOf(sampleDose),
                        activeMedicines = emptyList(),
                        isOnline = true,
                        onToggleSeniorMode = { settingsState = settingsState.copy(seniorMode = !settingsState.seniorMode) },
                        onAddMedicine = {},
                        onOpenReminder = {},
                        onConfirmDose = { confirmedDoseId = it },
                        onSnooze10 = {},
                        onSkipDose = {},
                        onRecordAsNeeded = {},
                        onSpeakDose = {},
                        onLoadDemoData = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_progress_card").assertIsDisplayed()
        assertTrue(composeRule.onAllNodes(hasTestTag("home_ai_scanner_btn")).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("home_lazy_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("dose_snooze_btn_dose_home_1")))
        composeRule.onNodeWithTag("dose_snooze_btn_dose_home_1").assertIsDisplayed()

        // Switch to Senior Mode: Snooze disappears, simple Yes/No buttons appear
        composeRule.onNodeWithTag("home_lazy_list").performScrollToNode(hasTestTag("senior_mode_toggle_chip"))
        composeRule.onNodeWithTag("senior_mode_toggle_chip").performClick()
        composeRule.waitForIdle()
        assertTrue(settingsState.seniorMode)
        composeRule.onNodeWithTag("home_lazy_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("dose_taken_btn_dose_home_1")))
        composeRule.onNodeWithTag("dose_skip_btn_dose_home_1").assertIsDisplayed()
        composeRule.onNodeWithTag("dose_taken_btn_dose_home_1").performClick()
        composeRule.waitForIdle()
        assertEquals("dose_home_1", confirmedDoseId)
    }

    @Test
    fun stage3_addMedicineScreen_validatesNameGeneratesIntervalTimesAndSaves() {
        var savedMedicine: MedicineEntity? = null
        val settings = AppSettings(language = "en", calendarType = "gregorian")

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(false)) {
                MediTimeTheme(isPersian = false) {
                    AddEditMedicineScreen(
                        settings = settings,
                        existingMedicine = null,
                        newMedicineId = "med_new_123",
                        activeProfileId = "profile_owner_local",
                        onSavePickedImage = { _, _ -> null },
                        onSaveCapturedBitmap = { _, _ -> "" },
                        onSave = { savedMedicine = it },
                        onBack = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Strength field ("دوز/غلظت") must not be displayed on Add Medicine screen
        assertTrue(composeRule.onAllNodesWithText(stringsFor(false).strengthLabel).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText(stringsFor(true).strengthLabel).fetchSemanticsNodes().isEmpty())

        // Attempt save with blank name -> stays blocked and shows error
        composeRule.onNodeWithTag("save_medicine_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(null, savedMedicine)
        composeRule.onNodeWithText("Please enter the medicine name.").assertIsDisplayed()

        // Fill name, select Every X hours, generate auto times, and save
        composeRule.onNodeWithTag("med_name_input").performScrollTo().performTextInput("Amoxicillin")
        composeRule.onNodeWithTag("freq_chip_EVERY_X_HOURS").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apply_interval_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_medicine_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(savedMedicine)
        assertEquals("Amoxicillin", savedMedicine!!.name)
        assertEquals(FrequencyType.EVERY_X_HOURS.key, savedMedicine!!.frequencyType)
        val entries = LocalJsonCodec.decodeScheduleEntries(savedMedicine!!.scheduleEntriesJson)
        assertEquals(3, entries.size) // default 8h -> 08:00, 16:00, 00:00
    }

    @Test
    fun stage4_reminderAlarmScreen_stopsAlarmOnExternalStatusChangeAndDisplaysPhoto() {
        val tempPhoto = File.createTempFile("med_alarm_photo_", ".png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            FileOutputStream(this).use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            deleteOnExit()
        }
        var doseState by mutableStateOf(
            DoseRecordEntity(
                id = "dose_alarm_1",
                medicineId = "med_1",
                profileId = "profile_owner_local",
                medicineName = "ویتامین D",
                medicineType = MedicineType.CAPSULE.key,
                medicineImagePath = tempPhoto.absolutePath,
                dosageAmount = 1.0,
                dosageUnit = "کپسول",
                scheduledDateEpochDay = LocalDate.now().toEpochDay(),
                scheduledTime = "10:00",
                scheduledAtMillis = System.currentTimeMillis(),
                status = DoseStatus.DUE_NOW.key,
            )
        )
        var startCount = 0
        var stopCount = 0
        var takenCalled = false

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(true)) {
                MediTimeTheme(isPersian = true) {
                    ReminderAlarmScreen(
                        settings = AppSettings(language = "fa"),
                        dose = doseState,
                        ttsSupported = false,
                        lastAnnouncementText = "زمان مصرف دارو",
                        onStartAlarmAndVoice = { startCount++ },
                        onStopAlarm = { stopCount++ },
                        onReplayVoice = {},
                        onConfirmTaken = { takenCalled = true },
                        onSnooze10 = {},
                        onSnooze30 = {},
                        onSkip = {},
                        onBack = {},
                        isAlarmPlaying = doseState.status == DoseStatus.DUE_NOW.key
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(1, startCount)
        composeRule.onNodeWithTag("reminder_medicine_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_audio_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_alarm_toggle_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(stopCount >= 1)

        // External notification action changes dose status -> stops alarm automatically
        doseState = doseState.copy(status = DoseStatus.SNOOZED.key)
        composeRule.waitForIdle()
        assertTrue(stopCount >= 2)

        // User confirms intake button
        composeRule.onNodeWithTag("alarm_taken_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(takenCalled)
    }

    @Test
    fun stage5_familyScreen_validatesEmptyMemberAndAcknowledgesCloudAlerts() {
        var savedProfile: FamilyProfileEntity? = null
        var ackedAlertId: String? = null
        val cloudAlerts = listOf(
            CloudCaregiverAlert(
                id = "alert_cloud_1",
                userId = "uid_1",
                profileId = "prof_1",
                profileName = "مادر",
                medicineName = "متفورمین",
                scheduledTime = "08:00",
                status = "OVERDUE",
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(false)) {
                MediTimeTheme(isPersian = false) {
                    FamilyScreen(
                        settings = AppSettings(language = "en"),
                        profiles = listOf(FamilyProfileEntity("prof_owner", "Me", FamilyRole.OWNER.key)),
                        allTodayDoses = emptyList(),
                        caregiverAlerts = emptyList(),
                        cloudUser = null,
                        cloudSyncState = CloudSyncUiState.Idle,
                        cloudCaregiverAlerts = cloudAlerts,
                        newProfileId = { "prof_new_2" },
                        onSelectActiveProfile = {},
                        onSaveProfile = { savedProfile = it },
                        onDeleteProfile = {},
                        onSaveAvatarImage = { _, _ -> null },
                        onSyncCloudNow = {},
                        onAcknowledgeCloudAlert = { ackedAlertId = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ack_cloud_alert_alert_cloud_1").performClick()
        composeRule.waitForIdle()
        assertEquals("alert_cloud_1", ackedAlertId)

        // Open add family member dialog -> verify empty name validation -> enter valid name -> save
        composeRule.onNodeWithTag("add_family_member_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_family_member_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(null, savedProfile)
        composeRule.onNodeWithText("Please enter member name").assertIsDisplayed()

        composeRule.onNodeWithTag("family_member_name_input").performTextInput("Father")
        composeRule.onNodeWithTag("save_family_member_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("Father", savedProfile?.name)
    }

    @Test
    fun stage6_settingsScreen_pinDialogAndAlarmTuningControlsWorkProperly() {
        var settingsState by mutableStateOf(AppSettings(language = "en", calendarType = "gregorian"))
        var previewedSound: String? = null
        var isPlaying by mutableStateOf(true)
        var stoppedTestAlarm = false

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(false)) {
                MediTimeTheme(isPersian = false) {
                    SettingsScreen(
                        settings = settingsState,
                        medicinesCount = 2,
                        profilesCount = 1,
                        isOnline = true,
                        cloudUser = null,
                        onUpdateSettings = { transform -> settingsState = transform(settingsState) },
                        onTestAlarmAndVoice = { isPlaying = true },
                        onLoadDemoData = {},
                        onClearDemoData = {},
                        onExportBackupJson = { "{}" },
                        onImportBackupJson = {},
                        onDeleteAllPersonalData = {},
                        isAlarmPlaying = isPlaying,
                        onStopTestAlarm = {
                            stoppedTestAlarm = true
                            isPlaying = false
                        },
                        onPreviewSound = { previewedSound = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Verify readiness overview card and stop button when ringing
        composeRule.onNodeWithTag("settings_readiness_card").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_test_alarm_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(stoppedTestAlarm)

        // Verify ringtone selection triggers preview callback, plus default snooze & grace period chips
        composeRule.onNodeWithTag("settings_sound_classic_bell").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("classic_bell", settingsState.alarmSound)
        assertEquals("classic_bell", previewedSound)

        composeRule.onNodeWithTag("settings_snooze_15").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(15, settingsState.defaultSnoozeMinutes)

        composeRule.onNodeWithTag("settings_grace_30").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(30, settingsState.gracePeriodMinutes)

        // Verify senior mode switch works smoothly
        composeRule.onNodeWithTag("settings_senior_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(settingsState.seniorMode)

        // Trigger App Lock PIN dialog -> reject short PIN -> save 4-digit PIN -> verify change PIN button
        composeRule.onNodeWithTag("settings_app_lock_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_pin_input").performTextInput("12")
        composeRule.onNodeWithTag("settings_pin_confirm_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN must be at least 4 digits").assertIsDisplayed()
        assertEquals(false, settingsState.appLockEnabled)

        composeRule.onNodeWithTag("settings_pin_input").performTextInput("34")
        composeRule.onNodeWithTag("settings_pin_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(settingsState.appLockEnabled)
        assertEquals("1234", settingsState.appLockPin)

        composeRule.onNodeWithTag("settings_change_pin_btn").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun stage7_narrow320dpSeniorPersian_reminderButtonsDoNotOverlap() {
        val sampleDose = DoseRecordEntity(
            id = "dose_narrow_1",
            medicineId = "med_narrow_1",
            profileId = "profile_owner_local",
            medicineName = "آتورواستاتین",
            medicineType = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            scheduledDateEpochDay = LocalDate.now().toEpochDay(),
            scheduledTime = "21:30",
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides stringsFor(true),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                MediTimeTheme(isPersian = true, seniorMode = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        ReminderAlarmScreen(
                            settings = AppSettings(language = "fa", seniorMode = true),
                            dose = sampleDose,
                            ttsSupported = true,
                            lastAnnouncementText = null,
                            onStartAlarmAndVoice = {},
                            onStopAlarm = {},
                            onReplayVoice = {},
                            onConfirmTaken = {},
                            onSnooze10 = {},
                            onSnooze30 = {},
                            onSkip = {},
                            onBack = {},
                            isAlarmPlaying = true,
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("alarm_snooze10_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("alarm_snooze30_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("alarm_skip_btn").performScrollTo().assertIsDisplayed()

        val b10 = composeRule.onNodeWithTag("alarm_snooze10_btn").fetchSemanticsNode().boundsInRoot
        val b30 = composeRule.onNodeWithTag("alarm_snooze30_btn").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Snooze buttons must not overlap horizontally on 320dp Senior RTL screens (b10=$b10, b30=$b30)",
            b10.right <= b30.left + 1f || b30.right <= b10.left + 1f
        )
    }

    @Test
    fun stage8_medicineDetails_prominentDeleteButtonConfirmsAndDeletes() {
        var deleted = false
        val med = MedicineEntity(
            id = "med_del_1",
            profileId = "profile_owner_local",
            name = "متفورمین",
            type = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            frequencyType = FrequencyType.ONCE_DAILY.key,
            scheduleEntriesJson = "[]",
            startDateEpochDay = LocalDate.now().toEpochDay(),
            isActive = true,
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides stringsFor(true)) {
                MediTimeTheme(isPersian = true) {
                    com.example.ui.screens.MedicineDetailsScreen(
                        settings = AppSettings(language = "fa"),
                        medicine = med,
                        recentDoses = emptyList(),
                        onBack = {},
                        onEdit = {},
                        onToggleActive = {},
                        onRestock = {},
                        onRecordPrn = {},
                        onDelete = { deleted = true },
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("details_delete_action_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(stringsFor(true).confirmDeleteTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(stringsFor(true).deleteMedicineBtn)[1].performClick()
        composeRule.waitForIdle()
        assertTrue(deleted)
    }

    @Test
    fun stage9_darkThemeAndNarrowHome_rendersHeroProgressAndDoseCardCleanly() {
        val sampleDose = DoseRecordEntity(
            id = "dose_dark_1",
            medicineId = "med_dark_1",
            profileId = "profile_owner_local",
            medicineName = "ویتامین B12",
            medicineType = MedicineType.TABLET.key,
            dosageAmount = 1.0,
            dosageUnit = "قرص",
            scheduledDateEpochDay = LocalDate.now().toEpochDay(),
            scheduledTime = "09:00",
            scheduledAtMillis = System.currentTimeMillis(),
            status = DoseStatus.DUE_NOW.key,
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppStrings provides stringsFor(true),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                MediTimeTheme(themeMode = "dark", isPersian = true, seniorMode = false) {
                    Box(modifier = Modifier.width(320.dp)) {
                        HomeScreen(
                            settings = AppSettings(language = "fa", themeMode = "dark"),
                            activeProfile = FamilyProfileEntity("profile_owner_local", "مادر"),
                            todayDoses = listOf(sampleDose),
                            activeMedicines = emptyList(),
                            isOnline = false,
                            onToggleSeniorMode = {},
                            onAddMedicine = {},
                            onOpenReminder = {},
                            onConfirmDose = {},
                            onSnooze10 = {},
                            onSkipDose = {},
                            onRecordAsNeeded = {},
                            onSpeakDose = {},
                            onLoadDemoData = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_progress_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_list")
            .performScrollToNode(hasTestTag("home_add_medicine_btn"))
        composeRule.onNodeWithTag("home_add_medicine_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_list")
            .performScrollToNode(hasTestTag("dose_card_dose_dark_1"))
        composeRule.onNodeWithTag("dose_card_dose_dark_1").assertIsDisplayed()
    }
}
