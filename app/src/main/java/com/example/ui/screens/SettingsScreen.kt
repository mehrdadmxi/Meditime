package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.reminder.AlarmAudioController
import com.example.reminder.DoseScheduler
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    medicinesCount: Int,
    profilesCount: Int,
    isOnline: Boolean,
    cloudUser: FirebaseUser?,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onTestAlarmAndVoice: () -> Unit,
    onLoadDemoData: () -> Unit,
    onClearDemoData: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onDeleteAllPersonalData: () -> Unit,
    isAlarmPlaying: Boolean = false,
    onStopTestAlarm: () -> Unit = {},
    onPreviewSound: (String) -> Unit = {},
) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val isFa = settings.language == "fa"
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var showPinDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(DoseScheduler.hasNotificationPermission(context)) }
    var exactAlarmOk by remember { mutableStateOf(DoseScheduler.canScheduleExactAlarms(context)) }
    var fullScreenOk by remember { mutableStateOf(DoseScheduler.canUseFullScreenIntent(context)) }
    var batteryUnrestricted by remember { mutableStateOf(DoseScheduler.isIgnoringBatteryOptimizations(context)) }
    var deviceAlarmVol by remember { mutableStateOf(AlarmAudioController.getDeviceAlarmVolumeInfo(context)) }
    val firebaseInitialized = remember { FirebaseApp.getApps(context).isNotEmpty() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = DoseScheduler.hasNotificationPermission(context)
                exactAlarmOk = DoseScheduler.canScheduleExactAlarms(context)
                fullScreenOk = DoseScheduler.canUseFullScreenIntent(context)
                batteryUnrestricted = DoseScheduler.isIgnoringBatteryOptimizations(context)
                deviceAlarmVol = AlarmAudioController.getDeviceAlarmVolumeInfo(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
        onUpdateSettings { it.copy(notificationsEnabled = granted) }
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onExportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val text = BufferedReader(InputStreamReader(input)).readText()
                onImportBackupJson(text)
            }
        }
    }

    val alarmSystemMuted = deviceAlarmVol.first == 0
    val alarmReady = settings.notificationsEnabled && notifGranted && exactAlarmOk && fullScreenOk && !alarmSystemMuted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("settings_scroll_container"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(s.settingsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        // 0. Readiness Overview Card
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_readiness_card")
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "وضعیت آمادگی یادآورها" else "Reminder Readiness",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatusBadgeChip(
                        label = if (alarmReady) {
                            if (isFa) "آماده و دقیق" else "Ready & Exact"
                        } else {
                            if (isFa) "نیاز به بررسی" else "Needs Attention"
                        },
                        ok = alarmReady
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusBadgeChip(
                        label = if (settings.seniorMode) s.seniorModeLabel else s.standardModeLabel,
                        ok = true
                    )
                    StatusBadgeChip(
                        label = if (isFa) "اعلان: ${if (notifGranted) "فعال" else "بسته"}" else "Alerts: ${if (notifGranted) "ON" else "OFF"}",
                        ok = notifGranted && settings.notificationsEnabled
                    )
                    StatusBadgeChip(
                        label = if (isFa) "آلارم دقیق: ${if (exactAlarmOk) "مجاز" else "محدود"}" else "Exact: ${if (exactAlarmOk) "OK" else "Limited"}",
                        ok = exactAlarmOk
                    )
                    StatusBadgeChip(
                        label = if (isFa) "نمایش تمام‌صفحه: ${if (fullScreenOk) "فعال" else "نیاز به مجوز"}" else "Screen Popup: ${if (fullScreenOk) "OK" else "Blocked"}",
                        ok = fullScreenOk
                    )
                }
                if (alarmSystemMuted) {
                    WarningBanner(
                        text = if (isFa) {
                            "صدای آلارم سیستم دستگاه روی صفر است. برای شنیدن زنگ، صدای زنگ گوشی را بالا ببرید."
                        } else {
                            "Device Alarm stream volume is muted. Raise system Alarm volume so alerts are audible."
                        }
                    )
                    TextButton(onClick = { DoseScheduler.openSoundSettings(context) }) {
                        Text(if (isFa) "باز کردن تنظیمات صدای دستگاه" else "Open Device Sound Settings")
                    }
                }
            }
        }

        // 1. Display, Language & Accessibility
        SettingsSectionCard(
            title = s.settingsGeneral,
            subtitle = if (isFa) "زبان، تقویم، پوسته و رابط سالمند" else "Language, calendar, theme & Senior Mode",
            icon = Icons.Filled.Settings
        ) {
            Text(s.languageLabel, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.language == "fa",
                    onClick = { onUpdateSettings { it.copy(language = "fa", calendarType = "jalali") } },
                    label = { Text("فارسی") },
                    modifier = Modifier.testTag("settings_lang_fa")
                )
                FilterChip(
                    selected = settings.language == "en",
                    onClick = { onUpdateSettings { it.copy(language = "en", calendarType = "gregorian") } },
                    label = { Text("English") },
                    modifier = Modifier.testTag("settings_lang_en")
                )
            }

            Text(s.calendarTypeLabel, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.calendarType == "jalali",
                    onClick = { onUpdateSettings { it.copy(calendarType = "jalali") } },
                    label = { Text(if (isFa) "شمسی (جلالی)" else "Jalali") }
                )
                FilterChip(
                    selected = settings.calendarType == "gregorian",
                    onClick = { onUpdateSettings { it.copy(calendarType = "gregorian") } },
                    label = { Text(if (isFa) "میلادی" else "Gregorian") }
                )
            }

            Text(s.themeLabel, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.themeMode == "light",
                    onClick = { onUpdateSettings { it.copy(themeMode = "light") } },
                    label = { Text(if (isFa) "روشن" else "Light") }
                )
                FilterChip(
                    selected = settings.themeMode == "dark",
                    onClick = { onUpdateSettings { it.copy(themeMode = "dark") } },
                    label = { Text(if (isFa) "تیره" else "Dark") }
                )
                FilterChip(
                    selected = settings.themeMode == "system",
                    onClick = { onUpdateSettings { it.copy(themeMode = "system") } },
                    label = { Text(if (isFa) "سیستم" else "System") }
                )
            }

            Text(s.timeFormatLabel, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.timeFormat24h,
                    onClick = { onUpdateSettings { it.copy(timeFormat24h = true) } },
                    label = { Text(if (isFa) "۲۴ ساعته" else "24-hour") }
                )
                FilterChip(
                    selected = !settings.timeFormat24h,
                    onClick = { onUpdateSettings { it.copy(timeFormat24h = false) } },
                    label = { Text(if (isFa) "۱۲ ساعته" else "12-hour") }
                )
            }

            HorizontalDivider()

            SettingSwitchRow(
                label = s.seniorModeLabel,
                subtitle = if (isFa) "متن درشت، دکمه‌های ساده بله/خیر و لحن آهسته‌تر صوتی" else "Extra-large text, Yes/No buttons & clearer voice cadence",
                checked = settings.seniorMode,
                onCheckedChange = { v -> onUpdateSettings { it.copy(seniorMode = v) } },
                testTag = "settings_senior_switch"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onLoadDemoData,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = s.loadDemoData,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onClearDemoData,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = s.clearDemoData,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Alarms, Ringtone & Voice Configuration
        SettingsSectionCard(
            title = s.settingsNotifications,
            subtitle = if (isFa) "شخصی‌سازی صدا، لرزش، تکرار و زمان تعویق" else "Customize sound, vibration, repeat & snooze",
            icon = Icons.Filled.NotificationsActive
        ) {
            SettingSwitchRow(
                label = if (isFa) "فعال بودن یادآورها" else "Enable Reminders",
                subtitle = if (isFa) "زمان‌بندی خودکار آلارم دقیق و اعلان‌ها" else "Schedule exact medication alarms and notifications",
                checked = settings.notificationsEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && !notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onUpdateSettings { it.copy(notificationsEnabled = enabled) }
                }
            )

            HorizontalDivider()

            Text(if (isFa) "آهنگ زنگ هشدار (با پیش‌شنوایی)" else "Alarm Ringtone (tap to preview)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "gentle_chime" to (if (isFa) "ملایم" else "Gentle Chime"),
                    "classic_bell" to (if (isFa) "کلاسیک" else "Classic Bell"),
                    "urgent_pulse" to (if (isFa) "آژیر فوری" else "Urgent Pulse"),
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = settings.alarmSound == key,
                        onClick = {
                            onUpdateSettings { it.copy(alarmSound = key) }
                            onPreviewSound(key)
                        },
                        leadingIcon = if (settings.alarmSound == key) {
                            { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(label) },
                        modifier = Modifier.testTag("settings_sound_$key")
                    )
                }
            }

            val alarmPct = (settings.alarmVolume * 100f).roundToInt()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (isFa) "بلندی صدای زنگ" else "Alarm Volume", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "${JalaliCalendar.formatInt(alarmPct, isFa)}${if (isFa) "٪" else "%"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = settings.alarmVolume,
                onValueChange = { v -> onUpdateSettings { it.copy(alarmVolume = v) } },
                modifier = Modifier.testTag("settings_alarm_volume_slider")
            )

            SettingSwitchRow(
                label = if (isFa) "اعلام صوتی نام دارو" else "Voice Announcements",
                subtitle = if (isFa) "خواندن نام و مقدار دارو به فارسی یا انگلیسی" else "Speaks medication name and dosage aloud",
                checked = settings.voiceEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(voiceEnabled = v) } }
            )

            AnimatedVisibility(visible = settings.voiceEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val voicePct = (settings.voiceVolume * 100f).roundToInt()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isFa) "بلندی صدای گوینده" else "Voice Volume", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${JalaliCalendar.formatInt(voicePct, isFa)}${if (isFa) "٪" else "%"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = settings.voiceVolume,
                        onValueChange = { v -> onUpdateSettings { it.copy(voiceVolume = v) } },
                        modifier = Modifier.testTag("settings_voice_volume_slider")
                    )
                }
            }

            SettingSwitchRow(
                label = if (isFa) "لرزش هنگام یادآوری" else "Vibration",
                checked = settings.vibrationEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(vibrationEnabled = v) } }
            )

            HorizontalDivider()

            Text(if (isFa) "مدت تعویق پیش‌فرض اعلان (دقیقه)" else "Default Snooze Duration (min)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    FilterChip(
                        selected = settings.defaultSnoozeMinutes == mins,
                        onClick = { onUpdateSettings { it.copy(defaultSnoozeMinutes = mins) } },
                        label = { Text(JalaliCalendar.formatInt(mins, isFa)) },
                        modifier = Modifier.testTag("settings_snooze_$mins")
                    )
                }
            }

            Text(if (isFa) "فاصله تکرار در صورت بی‌پاسخ ماندن (دقیقه)" else "Repeat Interval if Unanswered (min)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    FilterChip(
                        selected = settings.repeatIntervalMinutes == mins,
                        onClick = { onUpdateSettings { it.copy(repeatIntervalMinutes = mins) } },
                        label = { Text(JalaliCalendar.formatInt(mins, isFa)) }
                    )
                }
            }

            Text(if (isFa) "حداکثر تعداد یادآور پیاپی" else "Max Reminder Attempts", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5).forEach { cnt ->
                    FilterChip(
                        selected = settings.maxReminderAttempts == cnt,
                        onClick = { onUpdateSettings { it.copy(maxReminderAttempts = cnt) } },
                        label = { Text(JalaliCalendar.formatInt(cnt, isFa)) }
                    )
                }
            }

            Text(if (isFa) "مهلت ثبت قبل از «فراموش‌شده» (دقیقه)" else "Grace Period Before Missed (min)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { mins ->
                    FilterChip(
                        selected = settings.gracePeriodMinutes == mins,
                        onClick = { onUpdateSettings { it.copy(gracePeriodMinutes = mins) } },
                        label = { Text(JalaliCalendar.formatInt(mins, isFa)) },
                        modifier = Modifier.testTag("settings_grace_$mins")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTestAlarmAndVoice,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("test_alarm_btn"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Alarm, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = s.testAlarmBtn,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AnimatedVisibility(visible = isAlarmPlaying) {
                    OutlinedButton(
                        onClick = onStopTestAlarm,
                        modifier = Modifier.heightIn(min = 50.dp).testTag("stop_test_alarm_btn"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.dangerFg),
                        border = BorderStroke(1.dp, extras.dangerFg.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.StopCircle, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "توقف" else "Stop", maxLines = 1)
                    }
                }
            }
        }

        // 3. Caregiver, App Lock & Backup
        SettingsSectionCard(
            title = s.settingsPrivacy,
            subtitle = if (isFa) "مراقب، رمز ورود و پشتیبان‌گیری" else "Caregiver alerts, PIN lock & JSON backup",
            icon = Icons.Filled.Lock
        ) {
            SettingSwitchRow(
                label = if (isFa) "هشدار تأخیر برای مراقب" else "Caregiver Overdue Alerts",
                subtitle = if (isFa) "تنها برای پروفایل‌هایی که رضایت صریح داده‌اند ارسال می‌شود" else "Sent only for profiles with explicit consent granted",
                checked = settings.caregiverAlertsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(caregiverAlertsEnabled = v) } }
            )

            SettingSwitchRow(
                label = "${s.appLockTitle} (PIN)",
                checked = settings.appLockEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        showPinDialog = true
                    } else {
                        onUpdateSettings { it.copy(appLockEnabled = false, appLockPin = "") }
                    }
                },
                testTag = "settings_app_lock_switch"
            )

            AnimatedVisibility(visible = settings.appLockEnabled) {
                OutlinedButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("settings_change_pin_btn")
                ) {
                    Text(if (isFa) "تغییر رمز پین فعلی" else "Change Current PIN")
                }
            }

            HorizontalDivider()

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { exportDocLauncher.launch("MediTime_Backup_${System.currentTimeMillis()}.json") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_backup_btn"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.exportBackupBtn,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { importDocLauncher.launch(arrayOf("application/json", "text/plain")) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_backup_btn"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.importBackupBtn,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedButton(
                onClick = { showDeleteAllConfirm = true },
                modifier = Modifier.fillMaxWidth().testTag("delete_all_data_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.dangerFg),
                border = BorderStroke(1.dp, extras.dangerFg.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(s.deleteAllDataBtn)
            }
        }

        // 4. System Diagnostics & Reliability Guide
        SettingsSectionCard(
            title = s.settingsDiagnostics,
            subtitle = if (isFa) "پایداری زنگ‌ها در پس‌زمینه و وضعیت پایگاه داده" else "Background alarm reliability & health checks",
            icon = Icons.Filled.CheckCircle
        ) {
            WarningBanner(text = s.backgroundLimitNote)
            DiagnosticRow(
                label = if (isFa) "مجوز اعلان (POST_NOTIFICATIONS)" else "Notification Permission",
                ok = notifGranted,
                value = if (notifGranted) (if (isFa) "فعال" else "Granted") else (if (isFa) "غیرفعال" else "Denied")
            )
            DiagnosticRow(
                label = if (isFa) "مجوز آلارم دقیق (SCHEDULE_EXACT_ALARM)" else "Exact Alarm Permission",
                ok = exactAlarmOk,
                value = if (exactAlarmOk) (if (isFa) "مجاز" else "Allowed") else (if (isFa) "محدود" else "Restricted")
            )
            DiagnosticRow(
                label = if (isFa) "نمایش تمام‌صفحه هنگام آلارم" else "Full-Screen Alarm Display",
                ok = fullScreenOk,
                value = if (fullScreenOk) (if (isFa) "مجاز" else "Allowed") else (if (isFa) "محدود" else "Restricted")
            )
            DiagnosticRow(
                label = if (isFa) "حجم صدای آلارم سیستم" else "System Alarm Stream",
                ok = !alarmSystemMuted,
                value = "${JalaliCalendar.formatInt(deviceAlarmVol.first, isFa)} / ${JalaliCalendar.formatInt(deviceAlarmVol.second, isFa)}"
            )
            DiagnosticRow(
                label = if (isFa) "معافیت بهینه‌سازی باتری" else "Battery Optimization Exempt",
                ok = batteryUnrestricted,
                value = if (batteryUnrestricted) (if (isFa) "نامحدود" else "Unrestricted") else (if (isFa) "بهینه‌شده" else "Optimized")
            )
            DiagnosticRow(
                label = if (isFa) "پایگاه داده محلی Room" else "Local Room Database",
                ok = true,
                value = if (isFa) "$medicinesCount دارو / $profilesCount پروفایل" else "$medicinesCount meds / $profilesCount profiles"
            )
            DiagnosticRow(
                label = "Firebase Auth & Firestore Sync",
                ok = cloudUser != null,
                value = cloudUser?.email ?: (if (isFa) "حالت آفلاین محلی" else "Local offline mode")
            )
            DiagnosticRow(
                label = if (isFa) "وضعیت شبکه" else "Network Connectivity",
                ok = isOnline,
                value = if (isOnline) s.onlineLabel else s.offlineLabel
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { DoseScheduler.openAppNotificationSettings(context) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isFa) "اعلان سیستم" else "Notifications",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { DoseScheduler.openExactAlarmSettings(context) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isFa) "آلارم دقیق" else "Exact Alarms",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                OutlinedButton(
                    onClick = { DoseScheduler.openFullScreenIntentSettings(context) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isFa) "تنظیم مجوز نمایش آلارم روی صفحه قفل" else "Full-Screen Alarm Display Permission",
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = { DoseScheduler.openBatteryOptimizationSettings(context) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isFa) "تنظیمات باتری دستگاه (حالت بدون محدودیت)" else "Device Battery Optimization Settings",
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "MediTime Android v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showPinDialog) {
        PinSetupDialog(
            isFa = isFa,
            strings = s,
            onDismiss = { showPinDialog = false },
            onConfirmPin = { pin ->
                onUpdateSettings { it.copy(appLockEnabled = true, appLockPin = pin) }
                showPinDialog = false
            }
        )
    }

    if (showDeleteAllConfirm) {
        DeleteAllDataDialog(
            isFa = isFa,
            strings = s,
            onDismiss = { showDeleteAllConfirm = false },
            onConfirmDelete = {
                onDeleteAllPersonalData()
                showDeleteAllConfirm = false
            }
        )
    }
}
