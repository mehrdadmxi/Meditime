package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.firebase.configureAppCheck
import com.example.core.i18n.LocalAppStrings
import com.example.core.i18n.stringsFor
import com.example.reminder.AlarmUiVisibilityTracker
import com.example.reminder.DoseScheduler
import com.example.ui.screens.AddEditMedicineScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MedicineDetailsScreen
import com.example.ui.screens.MedicinesScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ReminderAlarmScreen
import com.example.ui.screens.ScheduleAndReportsScreen
import com.example.ui.screens.SettingsScreen
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.MediThemeExtras
import com.example.ui.theme.MediTimeTheme
import com.example.ui.viewmodel.MediTimeViewModel
import com.example.ui.viewmodel.MediTimeViewModelFactory

object MediRoutes {
    const val HOME = "home"
    const val MEDICINES = "medicines"
    const val SCHEDULE = "schedule"
    const val FAMILY = "family"
    const val SETTINGS = "settings"
    const val ADD_MEDICINE = "add_medicine"
    const val EDIT_MEDICINE = "edit_medicine/{medicineId}"
    const val MEDICINE_DETAILS = "medicine_details/{medicineId}"
    const val REMINDER = "reminder/{doseId}"
}

class MainActivity : ComponentActivity() {
    private val deepLinkDoseId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)
        DoseScheduler.ensureNotificationChannels(this)
        enableEdgeToEdge()

        deepLinkDoseId.value = intent?.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)

        setContent {
            DisposableEffect(Unit) {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, alarmIntent: Intent?) {
                        if (!AlarmUiVisibilityTracker.isMainActivityResumed) return
                        val firedId = alarmIntent?.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)
                        if (!firedId.isNullOrBlank()) {
                            deepLinkDoseId.value = firedId
                        }
                    }
                }
                ContextCompat.registerReceiver(
                    this@MainActivity,
                    receiver,
                    IntentFilter(DoseScheduler.ACTION_ALARM_FIRED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                onDispose {
                    runCatching { unregisterReceiver(receiver) }
                }
            }

            val viewModel: MediTimeViewModel = viewModel(
                factory = MediTimeViewModelFactory(applicationContext)
            )
            MediTimeRootApp(
                viewModel = viewModel,
                initialDoseId = deepLinkDoseId.value,
                onConsumeDeepLinkDoseId = { deepLinkDoseId.value = null }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AlarmUiVisibilityTracker.isMainActivityResumed = true
    }

    override fun onPause() {
        AlarmUiVisibilityTracker.isMainActivityResumed = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val doseId = intent.getStringExtra(DoseScheduler.EXTRA_DOSE_ID)
        if (!doseId.isNullOrBlank()) {
            deepLinkDoseId.value = doseId
        }
    }
}

@Composable
private fun MediTimeRootApp(
    viewModel: MediTimeViewModel,
    initialDoseId: String?,
    onConsumeDeepLinkDoseId: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val medicines by viewModel.activeMedicines.collectAsStateWithLifecycle()
    val todayDoses by viewModel.todayDoses.collectAsStateWithLifecycle()
    val allTodayDoses by viewModel.allTodayDoses.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedScheduleDate.collectAsStateWithLifecycle()
    val scheduleDoses by viewModel.scheduleDoses.collectAsStateWithLifecycle()
    val historyRange by viewModel.historyRange.collectAsStateWithLifecycle()
    val historyDoses by viewModel.historyDoses.collectAsStateWithLifecycle()
    val caregiverAlerts by viewModel.caregiverAlerts.collectAsStateWithLifecycle()
    val cloudUser by viewModel.cloudUser.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val cloudCaregiverAlerts by viewModel.cloudCaregiverAlerts.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val isAlarmPlaying by viewModel.isAlarmPlaying.collectAsStateWithLifecycle()
    val ttsSupported by viewModel.audioController.ttsSupported.collectAsStateWithLifecycle()
    val lastAnnouncementText by viewModel.audioController.lastAnnouncementText.collectAsStateWithLifecycle()

    val isPersian = settings.language == "fa"
    val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = remember(isPersian) { stringsFor(isPersian) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingInitialRoute by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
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
            val extras = MediThemeExtras
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(extras.screenBackgroundBrush)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(extras.ambientOrbPrimary, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.14f),
                            radius = size.maxDimension * 0.42f
                        ),
                        radius = size.maxDimension * 0.42f,
                        center = Offset(size.width * 0.85f, size.height * 0.14f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(extras.ambientOrbSecondary, Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.56f),
                            radius = size.maxDimension * 0.40f
                        ),
                        radius = size.maxDimension * 0.40f,
                        center = Offset(size.width * 0.12f, size.height * 0.56f)
                    )
                }
                when {
                    isAppLocked -> {
                        AppLockScreen(
                            isPersian = isPersian,
                            onUnlock = { pin -> viewModel.unlockWithPin(pin) }
                        )
                    }

                    !settings.onboardingCompleted -> {
                        OnboardingScreen(
                            settings = settings,
                            onUpdateSettings = viewModel::updateSettings,
                            onAddFirstMedicine = {
                                pendingInitialRoute = MediRoutes.ADD_MEDICINE
                                viewModel.updateSettings { it.copy(onboardingCompleted = true) }
                            },
                            onLoadDemoAndFinish = {
                                viewModel.seedDemoData()
                                viewModel.updateSettings { it.copy(onboardingCompleted = true) }
                            },
                            onFinish = {
                                viewModel.updateSettings { it.copy(onboardingCompleted = true) }
                            }
                        )
                    }

                    else -> {
                        val navController = rememberNavController()
                        val navBackStack by navController.currentBackStackEntryAsState()
                        val currentRoute = navBackStack?.destination?.route

                        LaunchedEffect(initialDoseId, pendingInitialRoute) {
                            when {
                                !initialDoseId.isNullOrBlank() -> {
                                    val target = initialDoseId
                                    onConsumeDeepLinkDoseId()
                                    navController.navigate("reminder/$target") {
                                        launchSingleTop = true
                                    }
                                }
                                pendingInitialRoute != null -> {
                                    val route = pendingInitialRoute!!
                                    pendingInitialRoute = null
                                    navController.navigate(route) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        }

                        val topRoutes = setOf(
                            MediRoutes.HOME,
                            MediRoutes.MEDICINES,
                            MediRoutes.SCHEDULE,
                            MediRoutes.FAMILY,
                            MediRoutes.SETTINGS
                        )
                        val showTopNav = currentRoute in topRoutes

                        val navItems = listOf(
                            Triple(MediRoutes.HOME, strings.navHome, Icons.Filled.Home),
                            Triple(MediRoutes.MEDICINES, strings.navMedicinesTab, Icons.Filled.Medication),
                            Triple(MediRoutes.SCHEDULE, strings.navSchedule, Icons.Filled.CalendarMonth),
                            Triple(MediRoutes.FAMILY, strings.navFamily, Icons.Filled.Group),
                            Triple(MediRoutes.SETTINGS, strings.navSettings, Icons.Filled.Settings),
                        )

                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 700.dp

                            Scaffold(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onBackground,
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (showTopNav && !useRail) {
                                        Column {
                                            HorizontalDivider(color = MediThemeExtras.glassBorder)
                                            NavigationBar(
                                                containerColor = MediThemeExtras.glassSurfaceElevated,
                                                tonalElevation = 0.dp
                                            ) {
                                                navItems.forEach { (route, label, icon) ->
                                                    NavigationBarItem(
                                                        selected = currentRoute == route,
                                                        onClick = {
                                                            navController.navigate(route) {
                                                                popUpTo(MediRoutes.HOME) { saveState = true }
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        },
                                                        alwaysShowLabel = true,
                                                        colors = NavigationBarItemDefaults.colors(
                                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        ),
                                                        icon = { Icon(icon, contentDescription = label) },
                                                        label = {
                                                            Text(
                                                                text = label,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = if (currentRoute == route) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("nav_$route")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (showTopNav && useRail) {
                                        NavigationRail(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ) {
                                            navItems.forEach { (route, label, icon) ->
                                                NavigationRailItem(
                                                    selected = currentRoute == route,
                                                    onClick = {
                                                        navController.navigate(route) {
                                                            popUpTo(MediRoutes.HOME) { saveState = true }
                                                            launchSingleTop = true
                                                            restoreState = true
                                                        }
                                                    },
                                                    colors = NavigationRailItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    ),
                                                    icon = { Icon(icon, contentDescription = label) },
                                                    label = { Text(label) },
                                                    modifier = Modifier.testTag("rail_$route")
                                                )
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxSize(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                                            NavHost(
                                                navController = navController,
                                                startDestination = MediRoutes.HOME,
                                                enterTransition = { fadeIn(animationSpec = tween(210)) },
                                                exitTransition = { fadeOut(animationSpec = tween(160)) }
                                            ) {
                                                composable(MediRoutes.HOME) {
                                                    HomeScreen(
                                                        settings = settings,
                                                        activeProfile = activeProfile,
                                                        todayDoses = todayDoses,
                                                        activeMedicines = medicines,
                                                        isOnline = isOnline,
                                                        onToggleSeniorMode = {
                                                            viewModel.updateSettings { it.copy(seniorMode = !it.seniorMode) }
                                                        },
                                                        onAddMedicine = {
                                                            navController.navigate(MediRoutes.ADD_MEDICINE)
                                                        },
                                                        onOpenReminder = { doseId ->
                                                            navController.navigate("reminder/$doseId")
                                                        },
                                                        onConfirmDose = viewModel::confirmDoseTaken,
                                                        onSnooze10 = { id -> viewModel.snoozeDose(id, 10) },
                                                        onSkipDose = viewModel::skipDose,
                                                        onRecordAsNeeded = viewModel::recordAsNeededDose,
                                                        onSpeakDose = viewModel::speakDose,
                                                        onLoadDemoData = viewModel::seedDemoData,
                                                        onToggleTheme = { currentlyDark ->
                                                            viewModel.updateSettings {
                                                                it.copy(themeMode = if (currentlyDark) "light" else "dark")
                                                            }
                                                        },
                                                    )
                                                }

                                                composable(MediRoutes.MEDICINES) {
                                                    MedicinesScreen(
                                                        settings = settings,
                                                        medicines = medicines,
                                                        onAddMedicine = {
                                                            navController.navigate(MediRoutes.ADD_MEDICINE)
                                                        },
                                                        onOpenDetails = { medId ->
                                                            navController.navigate("medicine_details/$medId")
                                                        },
                                                        onToggleActive = viewModel::toggleMedicineActive,
                                                        onLoadDemoData = viewModel::seedDemoData,
                                                        onClearDemoData = viewModel::clearDemoData,
                                                    )
                                                }

                                                composable(MediRoutes.SCHEDULE) {
                                                    ScheduleAndReportsScreen(
                                                        settings = settings,
                                                        selectedDate = selectedDate,
                                                        scheduleDoses = scheduleDoses,
                                                        historyRange = historyRange,
                                                        historyDoses = historyDoses,
                                                        medicines = medicines,
                                                        onSelectDate = viewModel::selectScheduleDate,
                                                        onSelectHistoryRange = viewModel::setHistoryRange,
                                                        onOpenReminder = { doseId ->
                                                            navController.navigate("reminder/$doseId")
                                                        },
                                                        onConfirmDose = viewModel::confirmDoseTaken,
                                                        onSnooze10 = { id -> viewModel.snoozeDose(id, 10) },
                                                        onSkipDose = viewModel::skipDose,
                                                        onSpeakDose = viewModel::speakDose,
                                                        onCorrectDose = viewModel::correctDoseStatus,
                                                        onRestockMedicine = viewModel::restockMedicine,
                                                        onGeneratePdfReport = viewModel::generatePdfReport,
                                                    )
                                                }

                                                composable(MediRoutes.FAMILY) {
                                                    FamilyScreen(
                                                        settings = settings,
                                                        profiles = profiles,
                                                        allTodayDoses = allTodayDoses,
                                                        caregiverAlerts = caregiverAlerts,
                                                        cloudUser = cloudUser,
                                                        cloudSyncState = cloudSyncState,
                                                        cloudCaregiverAlerts = cloudCaregiverAlerts,
                                                        newProfileId = viewModel::createNewProfileId,
                                                        onSelectActiveProfile = viewModel::setActiveProfile,
                                                        onSaveProfile = viewModel::saveFamilyProfile,
                                                        onDeleteProfile = viewModel::deleteFamilyProfile,
                                                        onSaveAvatarImage = viewModel::savePickedImage,
                                                        onSyncCloudNow = viewModel::syncWithCloud,
                                                        onAcknowledgeCloudAlert = viewModel::acknowledgeCloudAlert,
                                                    )
                                                }

                                                composable(MediRoutes.SETTINGS) {
                                                    SettingsScreen(
                                                        settings = settings,
                                                        medicinesCount = medicines.size,
                                                        profilesCount = profiles.size,
                                                        isOnline = isOnline,
                                                        cloudUser = cloudUser,
                                                        onUpdateSettings = viewModel::updateSettings,
                                                        onTestAlarmAndVoice = viewModel::testAlarmAndVoice,
                                                        onLoadDemoData = viewModel::seedDemoData,
                                                        onClearDemoData = viewModel::clearDemoData,
                                                        onExportBackupJson = viewModel::exportBackupJson,
                                                        onImportBackupJson = viewModel::importBackupJson,
                                                        onDeleteAllPersonalData = viewModel::deleteAllPersonalData,
                                                        isAlarmPlaying = isAlarmPlaying,
                                                        onStopTestAlarm = viewModel::stopActiveAlarm,
                                                        onPreviewSound = viewModel::previewAlarmSound,
                                                    )
                                                }

                                                composable(MediRoutes.ADD_MEDICINE) {
                                                    AddEditMedicineScreen(
                                                        settings = settings,
                                                        existingMedicine = null,
                                                        newMedicineId = viewModel.createNewMedicineId(),
                                                        activeProfileId = settings.activeProfileId,
                                                        onSavePickedImage = viewModel::savePickedImage,
                                                        onSaveCapturedBitmap = viewModel::saveCapturedBitmap,
                                                        onSave = { med ->
                                                            viewModel.saveMedicine(med) {
                                                                navController.popBackStack()
                                                            }
                                                        },
                                                        onBack = { navController.popBackStack() }
                                                    )
                                                }

                                                composable(
                                                    route = MediRoutes.EDIT_MEDICINE,
                                                    arguments = listOf(navArgument("medicineId") { type = NavType.StringType })
                                                ) { entry ->
                                                    val medId = entry.arguments?.getString("medicineId").orEmpty()
                                                    val med by viewModel.observeMedicine(medId).collectAsStateWithLifecycle(initialValue = null)
                                                    AddEditMedicineScreen(
                                                        settings = settings,
                                                        existingMedicine = med,
                                                        newMedicineId = medId,
                                                        activeProfileId = settings.activeProfileId,
                                                        onSavePickedImage = viewModel::savePickedImage,
                                                        onSaveCapturedBitmap = viewModel::saveCapturedBitmap,
                                                        onSave = { updated ->
                                                            viewModel.saveMedicine(updated) {
                                                                navController.popBackStack()
                                                            }
                                                        },
                                                        onBack = { navController.popBackStack() }
                                                    )
                                                }

                                                composable(
                                                    route = MediRoutes.MEDICINE_DETAILS,
                                                    arguments = listOf(navArgument("medicineId") { type = NavType.StringType })
                                                ) { entry ->
                                                    val medId = entry.arguments?.getString("medicineId").orEmpty()
                                                    val med by viewModel.observeMedicine(medId).collectAsStateWithLifecycle(initialValue = null)
                                                    val recent by viewModel.observeDosesForMedicine(medId).collectAsStateWithLifecycle(initialValue = emptyList())
                                                    MedicineDetailsScreen(
                                                        settings = settings,
                                                        medicine = med,
                                                        recentDoses = recent,
                                                        onBack = { navController.popBackStack() },
                                                        onEdit = { navController.navigate("edit_medicine/$medId") },
                                                        onToggleActive = { viewModel.toggleMedicineActive(medId) },
                                                        onRestock = { amt -> viewModel.restockMedicine(medId, amt) },
                                                        onRecordPrn = { med?.let { viewModel.recordAsNeededDose(it) } },
                                                        onDelete = {
                                                            viewModel.deleteMedicine(medId) {
                                                                navController.popBackStack()
                                                            }
                                                        }
                                                    )
                                                }

                                                composable(
                                                    route = MediRoutes.REMINDER,
                                                    arguments = listOf(navArgument("doseId") { type = NavType.StringType })
                                                ) { entry ->
                                                    val doseId = entry.arguments?.getString("doseId").orEmpty()
                                                    val dose by viewModel.observeDose(doseId).collectAsStateWithLifecycle(initialValue = null)
                                                    val linkedMedicine by viewModel.observeMedicine(dose?.medicineId.orEmpty()).collectAsStateWithLifecycle(initialValue = null)
                                                    ReminderAlarmScreen(
                                                        settings = settings,
                                                        dose = dose,
                                                        ttsSupported = ttsSupported,
                                                        lastAnnouncementText = lastAnnouncementText,
                                                        onStartAlarmAndVoice = viewModel::triggerAlarmAndVoiceForDose,
                                                        onStopAlarm = viewModel::stopActiveAlarm,
                                                        onReplayVoice = viewModel::speakDose,
                                                        onConfirmTaken = viewModel::confirmDoseTaken,
                                                        onSnooze10 = { id -> viewModel.snoozeDose(id, 10) },
                                                        onSnooze30 = { id -> viewModel.snoozeDose(id, 30) },
                                                        onSkip = viewModel::skipDose,
                                                        onBack = { navController.popBackStack() },
                                                        isAlarmPlaying = isAlarmPlaying,
                                                        fallbackImagePath = linkedMedicine?.imagePath,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockScreen(
    isPersian: Boolean,
    onUnlock: (String) -> Boolean,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (isPersian) "قفل امنیتی MediTime" else "MediTime App Lock",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                        pin = it
                        error = false
                    }
                },
                label = { Text(if (isPersian) "رمز عبور را وارد کنید" else "Enter PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                isError = error,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (error) {
                Text(
                    text = if (isPersian) "رمز اشتباه است" else "Incorrect PIN",
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = {
                    if (!onUnlock(pin)) error = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(if (isPersian) "باز کردن قفل" else "Unlock")
            }
        }
    }
}
