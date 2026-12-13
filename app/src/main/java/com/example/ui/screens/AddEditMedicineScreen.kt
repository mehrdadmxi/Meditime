package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.calendar.JalaliCalendar
import com.example.reminder.DoseScheduler
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.data.local.ScheduleTimeDose
import com.example.data.repository.MediTimeRepository
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.WarningBanner
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditMedicineScreen(
    settings: AppSettings,
    existingMedicine: MedicineEntity?,
    newMedicineId: String,
    activeProfileId: String,
    onSavePickedImage: suspend (android.net.Uri, String) -> String?,
    onSaveCapturedBitmap: suspend (android.graphics.Bitmap, String) -> String,
    onSave: (MedicineEntity) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val isFa = settings.language == "fa"
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var notifGranted by remember { mutableStateOf(DoseScheduler.hasNotificationPermission(context)) }
    var exactAlarmOk by remember { mutableStateOf(DoseScheduler.canScheduleExactAlarms(context)) }
    var fullScreenOk by remember { mutableStateOf(DoseScheduler.canUseFullScreenIntent(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = DoseScheduler.hasNotificationPermission(context)
                exactAlarmOk = DoseScheduler.canScheduleExactAlarms(context)
                fullScreenOk = DoseScheduler.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    var name by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.name.orEmpty())
    }
    var brand by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.brand.orEmpty())
    }
    var activeIngredient by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.activeIngredient.orEmpty())
    }
    var selectedType by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.let { MedicineType.fromKey(it.type) } ?: MedicineType.TABLET)
    }
    var imagePath by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.imagePath)
    }
    var dosageAmountStr by remember(existingMedicine) {
        mutableStateOf((existingMedicine?.dosageAmount ?: 1.0).toString().removeSuffix(".0"))
    }
    var dosageUnit by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.dosageUnit ?: if (isFa) "قرص" else "tablet")
    }
    var frequency by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.let { FrequencyType.fromKey(it.frequencyType) } ?: FrequencyType.ONCE_DAILY)
    }
    var intervalHoursStr by remember(existingMedicine) {
        mutableStateOf((existingMedicine?.intervalHours ?: 8).toString())
    }
    val scheduleEntries = remember(existingMedicine) {
        mutableStateListOf<ScheduleTimeDose>().apply {
            val decoded = existingMedicine?.let { LocalJsonCodec.decodeScheduleEntries(it.scheduleEntriesJson) }
            if (!decoded.isNullOrEmpty()) {
                addAll(decoded)
            } else {
                add(ScheduleTimeDose("08:00", 1.0, if (isFa) "قرص" else "tablet"))
            }
        }
    }
    var startDate by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.let { LocalDate.ofEpochDay(it.startDateEpochDay) } ?: LocalDate.now())
    }
    var endDate by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.endDateEpochDay?.let { LocalDate.ofEpochDay(it) })
    }
    val selectedDays = remember(existingMedicine) {
        mutableStateListOf<Int>().apply {
            val parsed = existingMedicine?.selectedDaysCsv?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            if (!parsed.isNullOrEmpty()) addAll(parsed) else addAll(listOf(1, 2, 3, 4, 5, 6, 7))
        }
    }
    var instructions by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.instructions.orEmpty())
    }
    var stockQtyStr by remember(existingMedicine) {
        mutableStateOf((existingMedicine?.stockQuantity ?: 20.0).toString().removeSuffix(".0"))
    }
    var stockUnit by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.stockUnit ?: dosageUnit)
    }
    var refillThresholdStr by remember(existingMedicine) {
        mutableStateOf((existingMedicine?.refillThreshold ?: 5.0).toString().removeSuffix(".0"))
    }
    var expirationDate by remember(existingMedicine) {
        mutableStateOf(existingMedicine?.expirationEpochDay?.let { LocalDate.ofEpochDay(it) })
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showTimePickerForIndex by remember { mutableIntStateOf(-2) } // -1 = add new
    var datePickerMode by remember { mutableStateOf<String?>(null) } // "START", "END", "EXP"

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = onSavePickedImage(uri, "med")
                if (path != null) imagePath = path
            }
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            scope.launch {
                imagePath = onSaveCapturedBitmap(bmp, "med_cam")
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraPreviewLauncher.launch(null)
    }

    // Sync default times when user taps a preset frequency on new medicine
    fun applyFrequencyPreset(freq: FrequencyType) {
        frequency = freq
        val amt = dosageAmountStr.toDoubleOrNull() ?: 1.0
        if (freq == FrequencyType.AS_NEEDED) {
            scheduleEntries.clear()
        } else if (freq == FrequencyType.EVERY_X_HOURS && existingMedicine == null) {
            val hrs = intervalHoursStr.toIntOrNull()?.coerceIn(1, 24) ?: 8
            val times = MediTimeRepository.generateIntervalTimes(hrs)
            scheduleEntries.clear()
            times.forEach { t -> scheduleEntries.add(ScheduleTimeDose(t, amt, dosageUnit)) }
        } else if (freq.defaultTimes.isNotEmpty() && existingMedicine == null) {
            scheduleEntries.clear()
            freq.defaultTimes.forEach { t ->
                scheduleEntries.add(ScheduleTimeDose(t, amt, dosageUnit))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("add_med_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.cancelBtn)
            }
            Text(
                text = if (existingMedicine == null) s.addMedicineTitle else s.editMedicineTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Photo Picker & Camera
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(
                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedicineThumbnail(
                    imagePath = imagePath,
                    medicineType = selectedType.key,
                    size = 72.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.medicinePictureLabel, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("med_pick_gallery_btn"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = s.pickFromGallery,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) cameraPreviewLauncher.launch(null)
                                else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("med_take_photo_btn"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = s.takePhoto,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Basic Info
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                validationError = null
            },
            label = { Text(s.medicineNameLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("med_name_input")
        )
        OutlinedTextField(
            value = brand,
            onValueChange = { brand = it },
            label = { Text(s.brandNameLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = activeIngredient,
            onValueChange = { activeIngredient = it },
            label = { Text(s.activeIngredientLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Medicine Type
        Text(s.medicineTypeLabel, style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MedicineType.entries.forEach { t ->
                FilterChip(
                    selected = selectedType == t,
                    onClick = { selectedType = t },
                    label = { Text(if (isFa) t.labelFa else t.labelEn) }
                )
            }
        }

        // Default Dosage
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = dosageAmountStr,
                onValueChange = { dosageAmountStr = it },
                label = { Text(s.dosageAmountLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("med_dosage_input")
            )
            OutlinedTextField(
                value = dosageUnit,
                onValueChange = {
                    dosageUnit = it
                    if (stockUnit.isBlank()) stockUnit = it
                },
                label = { Text(s.dosageUnitLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("med_unit_input")
            )
        }

        // Frequency
        Text(s.frequencyLabel, style = MaterialTheme.typography.titleMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FrequencyType.entries.forEach { f ->
                FilterChip(
                    selected = frequency == f,
                    onClick = { applyFrequencyPreset(f) },
                    label = { Text(if (isFa) f.labelFa else f.labelEn) },
                    modifier = Modifier.testTag("freq_chip_${f.key}")
                )
            }
        }

        if (frequency == FrequencyType.AS_NEEDED) {
            WarningBanner(text = s.asNeededHint)
        } else {
            if (frequency == FrequencyType.EVERY_X_HOURS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = intervalHoursStr,
                        onValueChange = { intervalHoursStr = it },
                        label = { Text(if (isFa) "فاصله ساعتی (مثلاً 8)" else "Interval hours (e.g. 8)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("interval_hours_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val hrs = intervalHoursStr.toIntOrNull()?.coerceIn(1, 24) ?: 8
                            val amt = dosageAmountStr.toDoubleOrNull() ?: 1.0
                            scheduleEntries.clear()
                            MediTimeRepository.generateIntervalTimes(hrs).forEach { t ->
                                scheduleEntries.add(ScheduleTimeDose(t, amt, dosageUnit))
                            }
                        },
                        modifier = Modifier.height(52.dp).testTag("apply_interval_btn")
                    ) {
                        Text(if (isFa) "تولید ساعات" else "Auto times")
                    }
                }
            }

            // Scheduled Times with per-time custom dosages
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.scheduledTimesLabel, style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = { showTimePickerForIndex = -1 },
                    modifier = Modifier.testTag("add_schedule_time_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(s.addTimeBtn)
                }
            }

            scheduleEntries.forEachIndexed { index, entry ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showTimePickerForIndex = index },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = JalaliCalendar.formatTime(entry.time, settings.timeFormat24h, isFa),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (scheduleEntries.size > 1) {
                                IconButton(onClick = { scheduleEntries.removeAt(index) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = s.deleteMedicineBtn)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = entry.dosageAmount.toString().removeSuffix(".0"),
                                onValueChange = { newVal ->
                                    val parsed = newVal.toDoubleOrNull() ?: entry.dosageAmount
                                    scheduleEntries[index] = entry.copy(dosageAmount = parsed)
                                },
                                label = { Text(s.dosageAmountLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = entry.dosageUnit,
                                onValueChange = { newUnit ->
                                    scheduleEntries[index] = entry.copy(dosageUnit = newUnit)
                                },
                                label = { Text(s.dosageUnitLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Dates
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { datePickerMode = "START" },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${s.startDateLabel}: ${JalaliCalendar.formatShortDate(startDate, settings.calendarType, isFa)}",
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { datePickerMode = "END" },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    val endTxt = endDate?.let { JalaliCalendar.formatShortDate(it, settings.calendarType, isFa) }
                        ?: s.optionalEndDateNone
                    Text(
                        text = "${s.endDateLabel}: $endTxt",
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Weekdays
            Text(s.selectedDaysLabel, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(6, 7, 1, 2, 3, 4, 5).forEach { isoDay ->
                    val checked = selectedDays.contains(isoDay)
                    FilterChip(
                        selected = checked,
                        onClick = {
                            if (checked && selectedDays.size > 1) selectedDays.remove(isoDay)
                            else if (!checked) selectedDays.add(isoDay)
                        },
                        label = { Text(JalaliCalendar.weekdayLabel(isoDay, isFa, short = true)) }
                    )
                }
            }
        }

        // Instructions
        OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = { Text(s.instructionsLabel) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        // Inventory Section
        Text(s.inventorySectionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = stockQtyStr,
                onValueChange = { stockQtyStr = it },
                label = { Text(s.currentStockLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = stockUnit,
                onValueChange = { stockUnit = it },
                label = { Text(s.stockUnitLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = refillThresholdStr,
                onValueChange = { refillThresholdStr = it },
                label = { Text(s.refillThresholdLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { datePickerMode = "EXP" },
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                val expLabel = expirationDate?.let { JalaliCalendar.formatShortDate(it, settings.calendarType, isFa) }
                    ?: s.expirationDateLabel
                Text(
                    text = expLabel,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (frequency != FrequencyType.AS_NEEDED && (!notifGranted || !exactAlarmOk || !fullScreenOk || !settings.notificationsEnabled)) {
            WarningBanner(
                text = if (!notifGranted) {
                    if (isFa) "برای زنگ هشدار دارو، مجوز اعلان باید فعال باشد." else "Notification permission is required for medicine alarms."
                } else if (!exactAlarmOk) {
                    if (isFa) "برای پخش دقیق زنگ در پس‌زمینه، مجوز آلارم دقیق را فعال کنید." else "Exact alarm permission helps alarms ring on time in the background."
                } else if (!fullScreenOk) {
                    if (isFa) "برای نمایش عکس و مشخصات دارو روی صفحه قفل هنگام آلارم، مجوز نمایش تمام‌صفحه را فعال کنید." else "Allow Full-Screen Alarm Display to show the medicine photo when locked."
                } else {
                    if (isFa) "اعلان‌ها در تنظیمات برنامه خاموش است؛ زنگ‌ها فعال نمی‌شوند." else "Reminders are disabled in Settings."
                }
            )
            if (!notifGranted || !exactAlarmOk || !fullScreenOk) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isFa) "فعال‌سازی اعلان" else "Allow Alerts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!exactAlarmOk) {
                        OutlinedButton(
                            onClick = { DoseScheduler.openExactAlarmSettings(context) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isFa) "مجوز آلارم دقیق" else "Exact Alarm", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!fullScreenOk) {
                        OutlinedButton(
                            onClick = { DoseScheduler.openFullScreenIntentSettings(context) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isFa) "نمایش روی صفحه" else "Full-Screen Alarm", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        if (validationError != null) {
            WarningBanner(text = validationError!!)
        }
        Button(
            onClick = {
                val trimmedName = name.trim()
                val amt = dosageAmountStr.toDoubleOrNull()
                if (trimmedName.isBlank()) {
                    validationError = if (isFa) "لطفاً نام دارو را وارد کنید." else "Please enter the medicine name."
                    return@Button
                }
                if (amt == null || amt <= 0.0) {
                    validationError = if (isFa) "مقدار مصرف باید بزرگتر از صفر باشد." else "Dosage amount must be greater than zero."
                    return@Button
                }
                if (frequency != FrequencyType.AS_NEEDED && scheduleEntries.isEmpty()) {
                    validationError = if (isFa) "حداقل یک ساعت یادآوری اضافه کنید." else "Add at least one reminder time."
                    return@Button
                }
                if (endDate != null && endDate!!.isBefore(startDate)) {
                    validationError = if (isFa) "تاریخ پایان نمی‌تواند قبل از تاریخ شروع باشد." else "End date cannot be earlier than start date."
                    return@Button
                }

                val entity = MedicineEntity(
                    id = existingMedicine?.id ?: newMedicineId,
                    profileId = existingMedicine?.profileId ?: activeProfileId,
                    name = trimmedName,
                    brand = brand.trim().takeIf { it.isNotBlank() },
                    activeIngredient = activeIngredient.trim().takeIf { it.isNotBlank() },
                    type = selectedType.key,
                    strength = existingMedicine?.strength,
                    imagePath = imagePath,
                    dosageAmount = amt,
                    dosageUnit = dosageUnit.trim().ifBlank { if (isFa) "عدد" else "unit" },
                    frequencyType = frequency.key,
                    intervalHours = intervalHoursStr.toIntOrNull()?.coerceIn(1, 72) ?: 8,
                    scheduleEntriesJson = LocalJsonCodec.encodeScheduleEntries(scheduleEntries.toList()),
                    startDateEpochDay = startDate.toEpochDay(),
                    endDateEpochDay = endDate?.toEpochDay(),
                    selectedDaysCsv = selectedDays.joinToString(","),
                    instructions = instructions.trim().takeIf { it.isNotBlank() },
                    stockQuantity = stockQtyStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    stockUnit = stockUnit.trim().ifBlank { dosageUnit },
                    refillThreshold = refillThresholdStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    expirationEpochDay = expirationDate?.toEpochDay(),
                    isActive = existingMedicine?.isActive ?: true,
                    isDemo = existingMedicine?.isDemo ?: false,
                    createdAt = existingMedicine?.createdAt ?: System.currentTimeMillis(),
                )
                onSave(entity)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("save_medicine_btn"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(s.saveMedicineBtn, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showTimePickerForIndex >= -1) {
        val current = if (showTimePickerForIndex >= 0 && showTimePickerForIndex < scheduleEntries.size) {
            scheduleEntries[showTimePickerForIndex].time
        } else "08:00"
        val parts = current.split(":")
        val timeState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 8,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = settings.timeFormat24h
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTimePickerForIndex = -2 },
            confirmButton = {
                TextButton(onClick = {
                    val formatted = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                    if (showTimePickerForIndex == -1) {
                        scheduleEntries.add(
                            ScheduleTimeDose(
                                time = formatted,
                                dosageAmount = dosageAmountStr.toDoubleOrNull() ?: 1.0,
                                dosageUnit = dosageUnit
                            )
                        )
                    } else if (showTimePickerForIndex in scheduleEntries.indices) {
                        scheduleEntries[showTimePickerForIndex] = scheduleEntries[showTimePickerForIndex].copy(time = formatted)
                    }
                    showTimePickerForIndex = -2
                }) { Text(s.confirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerForIndex = -2 }) { Text(s.cancelBtn) }
            },
            text = { TimePicker(state = timeState) }
        )
    }

    if (datePickerMode != null) {
        val initialDate = when (datePickerMode) {
            "START" -> startDate
            "END" -> endDate ?: startDate.plusDays(14)
            else -> expirationDate ?: LocalDate.now().plusMonths(6)
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { datePickerMode = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = pickerState.selectedDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    if (picked != null) {
                        when (datePickerMode) {
                            "START" -> startDate = picked
                            "END" -> endDate = picked
                            "EXP" -> expirationDate = picked
                        }
                    }
                    datePickerMode = null
                }) { Text(s.confirmBtn) }
            },
            dismissButton = {
                Row {
                    if (datePickerMode != "START") {
                        TextButton(onClick = {
                            if (datePickerMode == "END") endDate = null
                            if (datePickerMode == "EXP") expirationDate = null
                            datePickerMode = null
                        }) { Text(s.optionalEndDateNone) }
                    }
                    TextButton(onClick = { datePickerMode = null }) { Text(s.cancelBtn) }
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
