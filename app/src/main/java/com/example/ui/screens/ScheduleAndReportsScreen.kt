package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MedicineEntity
import com.example.ui.components.DoseCard
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleAndReportsScreen(
    settings: AppSettings,
    selectedDate: LocalDate,
    scheduleDoses: List<DoseRecordEntity>,
    historyRange: Pair<LocalDate, LocalDate>,
    historyDoses: List<DoseRecordEntity>,
    medicines: List<MedicineEntity>,
    onSelectDate: (LocalDate) -> Unit,
    onSelectHistoryRange: (LocalDate, LocalDate) -> Unit,
    onOpenReminder: (String) -> Unit,
    onConfirmDose: (String) -> Unit,
    onSnooze10: (String) -> Unit,
    onSkipDose: (String) -> Unit,
    onSpeakDose: (DoseRecordEntity) -> Unit,
    onCorrectDose: (String, DoseStatus, String) -> Unit,
    onRestockMedicine: (String, Double) -> Unit,
    onGeneratePdfReport: suspend () -> File,
) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val isFa = settings.language == "fa"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) } // 0=Schedule, 1=History/Charts, 2=Inventory

    var doseToCorrect by remember { mutableStateOf<DoseRecordEntity?>(null) }
    var medToRestock by remember { mutableStateOf<MedicineEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = activeTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text(s.navSchedule, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_schedule")
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = {
                    Text(
                        text = if (isFa) "گزارش‌ها" else "Reports",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("tab_history")
            )
            Tab(
                selected = activeTab == 2,
                onClick = { activeTab = 2 },
                text = {
                    Text(
                        text = if (isFa) "موجودی" else "Inventory",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("tab_inventory")
            )
        }

        when (activeTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = { onSelectDate(selectedDate.minusDays(1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Prev")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = JalaliCalendar.formatDate(selectedDate, settings.calendarType, isFa),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (selectedDate == LocalDate.now()) {
                                        Text(
                                            text = s.filterToday,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = { onSelectDate(selectedDate.plusDays(1)) }) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next")
                                }
                            }
                        }
                    }

                    if (scheduleDoses.isEmpty()) {
                        item {
                            Text(
                                text = s.noUpcomingReminder,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    } else {
                        items(scheduleDoses, key = { it.id }) { dose ->
                            DoseCard(
                                dose = dose,
                                seniorMode = settings.seniorMode,
                                is24h = settings.timeFormat24h,
                                isPersian = isFa,
                                onOpenReminder = { onOpenReminder(dose.id) },
                                onMarkTaken = { onConfirmDose(dose.id) },
                                onSnooze10 = { onSnooze10(dose.id) },
                                onSkip = { onSkipDose(dose.id) },
                                onSpeak = { onSpeakDose(dose) }
                            )
                        }
                    }
                }
            }

            1 -> {
                val today = LocalDate.now()
                val total = historyDoses.size
                val taken = historyDoses.count { it.status == DoseStatus.TAKEN.key }
                val missed = historyDoses.count { it.status == DoseStatus.MISSED.key }
                val skipped = historyDoses.count { it.status == DoseStatus.SKIPPED.key }
                val adherencePct = if (total > 0) (taken * 100) / total else 0

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = historyRange == (today to today),
                                onClick = { onSelectHistoryRange(today, today) },
                                label = { Text(s.filterToday) }
                            )
                            FilterChip(
                                selected = historyRange == (today.minusDays(1) to today.minusDays(1)),
                                onClick = { onSelectHistoryRange(today.minusDays(1), today.minusDays(1)) },
                                label = { Text(s.filterYesterday) }
                            )
                            FilterChip(
                                selected = historyRange == (today.minusDays(6) to today),
                                onClick = { onSelectHistoryRange(today.minusDays(6), today) },
                                label = { Text(s.filter7Days) }
                            )
                            FilterChip(
                                selected = historyRange == (today.minusDays(29) to today),
                                onClick = { onSelectHistoryRange(today.minusDays(29), today) },
                                label = { Text(s.filter30Days) }
                            )
                        }
                    }

                    // Summary & Adherence Card
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(s.adherenceRateLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = JalaliCalendar.toLocalizedDigits("$adherencePct%", isFa),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("${s.scheduledDoses}: ${JalaliCalendar.formatInt(total, isFa)}")
                                    Text("${s.statusTaken}: ${JalaliCalendar.formatInt(taken, isFa)}", color = extras.successFg, fontWeight = FontWeight.SemiBold)
                                    Text("${s.statusMissed}: ${JalaliCalendar.formatInt(missed, isFa)}", color = extras.dangerFg, fontWeight = FontWeight.SemiBold)
                                    Text("${s.statusSkipped}: ${JalaliCalendar.formatInt(skipped, isFa)}", color = extras.warningFg, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = s.adherenceMedicalDisclaimer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (missed > 0 || skipped > 0) {
                                    WarningBanner(text = s.missedDoseSafetyNote)
                                }
                            }
                        }
                    }

                    // Bar Chart of Daily Adherence
                    item {
                        AdherenceBarChart(
                            doses = historyDoses,
                            startDate = historyRange.first,
                            endDate = historyRange.second,
                            calendarType = settings.calendarType,
                            isPersian = isFa
                        )
                    }

                    // Export Doctor PDF Report
                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    val file = onGeneratePdfReport()
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, s.exportPdfReportBtn))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("export_pdf_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.exportPdfReportBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Intake History Rows with Manual Correction
                    items(historyDoses, key = { it.id }) { dose ->
                        val dateStr = JalaliCalendar.formatShortDate(
                            LocalDate.ofEpochDay(dose.scheduledDateEpochDay),
                            settings.calendarType,
                            isFa
                        )
                        val timeStr = JalaliCalendar.formatTime(dose.scheduledTime, settings.timeFormat24h, isFa)
                        val auditCount = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson).size
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dose.medicineName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("$dateStr • $timeStr", style = MaterialTheme.typography.bodySmall)
                                    if (auditCount > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                            Text("${s.auditHistoryTitle}: ${JalaliCalendar.formatInt(auditCount, isFa)}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                StatusPill(statusKey = dose.status)
                                IconButton(
                                    onClick = { doseToCorrect = dose },
                                    modifier = Modifier.testTag("correct_dose_btn_${dose.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = s.correctDoseBtn)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(medicines, key = { it.id }) { med ->
                        val lowStock = med.stockQuantity <= med.refillThreshold && med.refillThreshold > 0
                        val denom = (med.refillThreshold * 4.0).coerceAtLeast(med.stockQuantity).coerceAtLeast(1.0)
                        val ratio = (med.stockQuantity / denom).toFloat().coerceIn(0f, 1f)
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    MedicineThumbnail(med.imagePath, med.type, size = 48.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(med.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        val q = JalaliCalendar.toLocalizedDigits(med.stockQuantity.toString().removeSuffix(".0"), isFa)
                                        Text("${s.currentStockLabel}: $q ${med.stockUnit}")
                                    }
                                    OutlinedButton(
                                        onClick = { medToRestock = med },
                                        modifier = Modifier.heightIn(min = 44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(s.restockBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = if (lowStock) extras.warningFg else MaterialTheme.colorScheme.primary,
                                    trackColor = extras.chartTrack,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                                )
                                if (lowStock) {
                                    WarningBanner(text = s.lowStockWarning)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    doseToCorrect?.let { dose ->
        var note by remember { mutableStateOf("") }
        val auditList = LocalJsonCodec.decodeAuditHistory(dose.auditHistoryJson)
        AlertDialog(
            onDismissRequest = { doseToCorrect = null },
            title = { Text("${s.correctDoseBtn}: ${dose.medicineName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(if (isFa) "علت اصلاح (اختیاری)" else "Correction note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                onCorrectDose(dose.id, DoseStatus.TAKEN, note)
                                doseToCorrect = null
                            }
                        ) { Text(s.statusTaken, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        OutlinedButton(
                            onClick = {
                                onCorrectDose(dose.id, DoseStatus.SKIPPED, note)
                                doseToCorrect = null
                            }
                        ) { Text(s.statusSkipped, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        OutlinedButton(
                            onClick = {
                                onCorrectDose(dose.id, DoseStatus.MISSED, note)
                                doseToCorrect = null
                            }
                        ) { Text(s.statusMissed, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (auditList.isNotEmpty()) {
                        Text(s.auditHistoryTitle, style = MaterialTheme.typography.labelLarge)
                        auditList.takeLast(3).forEach { entry ->
                            Text("• ${entry.previousStatus} → ${entry.newStatus}: ${entry.note}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { doseToCorrect = null }) { Text(s.cancelBtn) }
            }
        )
    }

    medToRestock?.let { med ->
        var amount by remember { mutableStateOf("10") }
        AlertDialog(
            onDismissRequest = { medToRestock = null },
            title = { Text("${s.restockBtn}: ${med.name}") },
            text = {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(s.currentStockLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = amount.toDoubleOrNull() ?: 0.0
                    if (v > 0) onRestockMedicine(med.id, v)
                    medToRestock = null
                }) { Text(s.confirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { medToRestock = null }) { Text(s.cancelBtn) }
            }
        )
    }
}

@Composable
private fun AdherenceBarChart(
    doses: List<DoseRecordEntity>,
    startDate: LocalDate,
    endDate: LocalDate,
    calendarType: String,
    isPersian: Boolean,
) {
    val days = remember(startDate, endDate) {
        val list = mutableListOf<LocalDate>()
        var d = endDate.minusDays(6).let { if (it.isBefore(startDate)) startDate else it }
        while (!d.isAfter(endDate) && list.size < 7) {
            list.add(d)
            d = d.plusDays(1)
        }
        list
    }

    val bars = remember(doses, days) {
        days.map { day ->
            val dayDoses = doses.filter { it.scheduledDateEpochDay == day.toEpochDay() }
            val pct = if (dayDoses.isEmpty()) 0f
            else dayDoses.count { it.status == DoseStatus.TAKEN.key }.toFloat() / dayDoses.size.toFloat()
            day to pct
        }
    }

    val extras = MediThemeExtras
    val barTopColor = MaterialTheme.colorScheme.primary
    val barBottomColor = MaterialTheme.colorScheme.secondary

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (isPersian) "نمودار پایبندی روزانه (۷ روز اخیر)" else "Daily Adherence Chart",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = bars.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.48f).coerceAtMost(36.dp.toPx())
                    bars.forEachIndexed { idx, (_, ratio) ->
                        val left = idx * slotW + (slotW - barW) / 2f
                        // Background track
                        drawRoundRect(
                            color = extras.chartTrack,
                            topLeft = Offset(left, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                        val barH = (size.height * ratio).coerceAtLeast(if (ratio > 0f) 10f else 0f)
                        if (barH > 0f) {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(barTopColor, barBottomColor),
                                    startY = size.height - barH,
                                    endY = size.height
                                ),
                                topLeft = Offset(left, size.height - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(14f, 14f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                bars.forEach { (day, _) ->
                    Text(
                        text = JalaliCalendar.formatShortDate(day, calendarType, isPersian).takeLast(5),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
