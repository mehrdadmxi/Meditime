package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.FrequencyType
import com.example.data.local.MedicineEntity
import com.example.ui.components.DoseCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediTimeLogo
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.OnlineOfflineChip
import com.example.ui.components.SeniorModeQuickChip
import com.example.ui.components.ThemeModeQuickChip
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    settings: AppSettings,
    activeProfile: FamilyProfileEntity?,
    todayDoses: List<DoseRecordEntity>,
    activeMedicines: List<MedicineEntity>,
    isOnline: Boolean,
    onToggleSeniorMode: () -> Unit,
    onAddMedicine: () -> Unit,
    onOpenReminder: (String) -> Unit,
    onConfirmDose: (String) -> Unit,
    onSnooze10: (String) -> Unit,
    onSkipDose: (String) -> Unit,
    onRecordAsNeeded: (MedicineEntity) -> Unit,
    onSpeakDose: (DoseRecordEntity) -> Unit,
    onLoadDemoData: () -> Unit,
    onToggleTheme: (Boolean) -> Unit = {},
) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val isFa = settings.language == "fa"
    val senior = settings.seniorMode
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showQuickRecordDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val currentHour = LocalTime.now().hour
    val greeting = when {
        currentHour < 12 -> s.greetingMorning
        currentHour < 17 -> s.greetingAfternoon
        else -> s.greetingEvening
    }
    val dateLabel = JalaliCalendar.formatDate(LocalDate.now(), settings.calendarType, isFa)
    val timeLabel = JalaliCalendar.formatEpochMillisTime(nowMillis, settings.timeFormat24h, isFa)

    val totalDoses = todayDoses.size
    val completedDoses = todayDoses.count { it.status == DoseStatus.TAKEN.key }
    val missedDoses = todayDoses.count { it.status == DoseStatus.MISSED.key }
    val pendingDoses = todayDoses.count {
        it.status == DoseStatus.UPCOMING.key || it.status == DoseStatus.DUE_NOW.key || it.status == DoseStatus.SNOOZED.key
    }
    val progressTarget = if (totalDoses > 0) completedDoses.toFloat() / totalDoses.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "progress"
    )

    val nextDose = todayDoses.firstOrNull {
        it.status == DoseStatus.DUE_NOW.key || it.status == DoseStatus.UPCOMING.key || it.status == DoseStatus.SNOOZED.key
    }

    val lowStockMeds = activeMedicines.filter { it.isActive && it.stockQuantity <= it.refillThreshold && it.refillThreshold > 0 }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home_lazy_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        MediTimeLogo(size = if (senior) 54.dp else 46.dp)
                        Column {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "$dateLabel  •  $timeLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OnlineOfflineChip(isOnline = isOnline)
                    SeniorModeQuickChip(seniorMode = senior, onToggle = onToggleSeniorMode)
                    ThemeModeQuickChip(
                        isDark = extras.isDark,
                        isPersian = isFa,
                        onToggle = { onToggleTheme(extras.isDark) }
                    )
                }
            }
        }

        // Low stock warning if any
        if (lowStockMeds.isNotEmpty() && !senior) {
            item {
                WarningBanner(
                    text = "${s.lowStockWarning} (${lowStockMeds.joinToString(", ") { it.name }})"
                )
            }
        }

        // Luminous Frosted Hero Daily Progress Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("daily_progress_card"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extras.heroBrush)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.todaysProgress,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                        ) {
                            Text(
                                text = JalaliCalendar.toLocalizedDigits("$completedDoses / $totalDoses", isFa),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.24f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (senior) 14.dp else 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeroProgressStatTile(
                            count = totalDoses,
                            label = s.scheduledDoses,
                            isPersian = isFa,
                            modifier = Modifier.weight(1f)
                        )
                        HeroProgressStatTile(
                            count = completedDoses,
                            label = s.completedDoses,
                            isPersian = isFa,
                            modifier = Modifier.weight(1f)
                        )
                        HeroProgressStatTile(
                            count = pendingDoses,
                            label = s.pendingDoses,
                            isPersian = isFa,
                            modifier = Modifier.weight(1f)
                        )
                        HeroProgressStatTile(
                            count = missedDoses,
                            label = s.missedDoses,
                            isPersian = isFa,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Next Reminder Frosted Glass Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = extras.glassSurface),
                border = BorderStroke(1.dp, extras.glassBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                onClick = { nextDose?.let { onOpenReminder(it.id) } }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    extras.glassHighlight.copy(alpha = 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val nextPhoto = nextDose?.medicineImagePath?.takeIf { it.isNotBlank() && File(it).exists() }
                    if (nextDose != null && nextPhoto != null) {
                        MedicineThumbnail(
                            imagePath = nextPhoto,
                            medicineType = nextDose.medicineType,
                            size = if (senior) 56.dp else 48.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(if (senior) 52.dp else 44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (senior) 28.dp else 24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.nextReminder,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        if (nextDose != null) {
                            val t = JalaliCalendar.formatTime(nextDose.scheduledTime, settings.timeFormat24h, isFa)
                            val amt = JalaliCalendar.toLocalizedDigits(nextDose.dosageAmount.toString().removeSuffix(".0"), isFa)
                            Text(
                                text = "${nextDose.medicineName} • $t ($amt ${nextDose.dosageUnit})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = s.noUpcomingReminder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Primary Actions: + Add Medicine, Record Intake
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddMedicine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (senior) 60.dp else 52.dp)
                        .testTag("home_add_medicine_btn"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.addNewMedicineBtn, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { showQuickRecordDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (senior) 56.dp else 48.dp)
                        .testTag("home_record_intake_btn"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.recordIntakeBtn, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Today's Medicines Section Title
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.todaysMedicinesTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(7.dp).size(18.dp)
                    )
                }
            }
        }

        if (todayDoses.isEmpty()) {
            item {
                EmptyStateCard(
                    title = s.emptyMedicinesTitle,
                    tip = s.emptyMedicinesTip,
                    primaryActionLabel = s.addNewMedicineBtn,
                    onPrimaryAction = onAddMedicine,
                    secondaryActionLabel = s.loadDemoData,
                    onSecondaryAction = onLoadDemoData,
                )
            }
        } else {
            items(todayDoses, key = { it.id }) { dose ->
                DoseCard(
                    dose = dose,
                    seniorMode = senior,
                    is24h = settings.timeFormat24h,
                    isPersian = isFa,
                    onOpenReminder = { onOpenReminder(dose.id) },
                    onMarkTaken = { onConfirmDose(dose.id) },
                    onSnooze10 = { onSnooze10(dose.id) },
                    onSkip = { onSkipDose(dose.id) },
                    onSpeak = { onSpeakDose(dose) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }

    if (showQuickRecordDialog) {
        val pendingOrPrnDoses = todayDoses.filter {
            it.status == DoseStatus.UPCOMING.key || it.status == DoseStatus.DUE_NOW.key || it.status == DoseStatus.SNOOZED.key
        }
        val asNeededMeds = activeMedicines.filter {
            it.isActive && it.frequencyType == FrequencyType.AS_NEEDED.key
        }
        AlertDialog(
            onDismissRequest = { showQuickRecordDialog = false },
            title = { Text(s.recordIntakeBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pendingOrPrnDoses.isEmpty() && asNeededMeds.isEmpty()) {
                        Text(s.noUpcomingReminder)
                    } else {
                        pendingOrPrnDoses.forEach { dose ->
                            Button(
                                onClick = {
                                    onConfirmDose(dose.id)
                                    showQuickRecordDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${dose.medicineName} (${JalaliCalendar.formatTime(dose.scheduledTime, settings.timeFormat24h, isFa)})")
                            }
                        }
                        asNeededMeds.forEach { med ->
                            OutlinedButton(
                                onClick = {
                                    onRecordAsNeeded(med)
                                    showQuickRecordDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${med.name} (PRN)")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickRecordDialog = false }) {
                    Text(s.cancelBtn)
                }
            }
        )
    }
}

@Composable
private fun HeroProgressStatTile(
    count: Int,
    label: String,
    isPersian: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.18f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = JalaliCalendar.formatInt(count, isPersian),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.90f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
