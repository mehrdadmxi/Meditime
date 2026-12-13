package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import java.time.LocalDate

@Composable
fun MedicineDetailsScreen(
    settings: AppSettings,
    medicine: MedicineEntity?,
    recentDoses: List<DoseRecordEntity>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onRestock: (Double) -> Unit,
    onRecordPrn: () -> Unit,
    onDelete: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val isFa = settings.language == "fa"
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRestockDialog by remember { mutableStateOf(false) }
    var restockAmountStr by remember { mutableStateOf("10") }

    if (medicine == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.cancelBtn)
            }
            Text("Medicine not found.")
        }
        return
    }

    val typeEnum = MedicineType.fromKey(medicine.type)
    val freqEnum = FrequencyType.fromKey(medicine.frequencyType)
    val entries = LocalJsonCodec.decodeScheduleEntries(medicine.scheduleEntriesJson)
    val lowStock = medicine.stockQuantity <= medicine.refillThreshold && medicine.refillThreshold > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.cancelBtn)
                }
                Text(s.medicineDetailsTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("details_edit_btn")) {
                    Icon(Icons.Filled.Edit, contentDescription = s.editMedicineTitle)
                }
                IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.testTag("details_delete_btn")) {
                    Icon(Icons.Filled.Delete, contentDescription = s.deleteMedicineBtn, tint = extras.dangerFg)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MedicineThumbnail(
                    imagePath = medicine.imagePath,
                    medicineType = medicine.type,
                    size = 86.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medicine.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (!medicine.brand.isNullOrBlank()) {
                        Text(medicine.brand, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val typeTxt = if (isFa) typeEnum.labelFa else typeEnum.labelEn
                    val strengthTxt = medicine.strength?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    Text("$typeTxt$strengthTxt", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    if (!medicine.activeIngredient.isNullOrBlank()) {
                        Text("${s.activeIngredientLabel}: ${medicine.activeIngredient}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (lowStock) {
            WarningBanner(text = s.lowStockWarning)
        }

        // Schedule Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.scheduledTimesLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (isFa) freqEnum.labelFa else freqEnum.labelEn, color = MaterialTheme.colorScheme.primary)
                if (freqEnum == FrequencyType.AS_NEEDED) {
                    Text(s.asNeededHint, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onRecordPrn, modifier = Modifier.fillMaxWidth()) {
                        Text(s.recordIntakeBtn)
                    }
                } else {
                    entries.forEach { entry ->
                        val t = JalaliCalendar.formatTime(entry.time, settings.timeFormat24h, isFa)
                        val amt = JalaliCalendar.toLocalizedDigits(entry.dosageAmount.toString().removeSuffix(".0"), isFa)
                        Text("• $t — $amt ${entry.dosageUnit}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (!medicine.instructions.isNullOrBlank()) {
                    Text("${s.instructionsLabel}: ${medicine.instructions}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Inventory Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.inventorySectionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Icon(Icons.Filled.Inventory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                val qtyTxt = JalaliCalendar.toLocalizedDigits(medicine.stockQuantity.toString().removeSuffix(".0"), isFa)
                val thrTxt = JalaliCalendar.toLocalizedDigits(medicine.refillThreshold.toString().removeSuffix(".0"), isFa)
                Text("${s.currentStockLabel}: $qtyTxt ${medicine.stockUnit} (${s.refillThresholdLabel}: $thrTxt)")
                medicine.expirationEpochDay?.let { exp ->
                    val expDate = JalaliCalendar.formatDate(LocalDate.ofEpochDay(exp), settings.calendarType, isFa, includeWeekday = false)
                    Text("${s.expirationDateLabel}: $expDate", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = { showRestockDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.restockBtn)
                }
            }
        }

        // Pause / Resume & Edit
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onToggleActive,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (medicine.isActive) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (medicine.isActive) s.pauseMedicineBtn else s.resumeMedicineBtn,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onEdit,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(s.editMedicineTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Prominent Delete Medicine Button matching Edit Medicine visibility
        Button(
            onClick = { showDeleteConfirm = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("details_delete_action_btn"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = extras.dangerFg,
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(Icons.Filled.Delete, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.deleteMedicineBtn,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Recent Doses
        if (recentDoses.isNotEmpty()) {
            Text(s.historyAndReportsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            recentDoses.take(10).forEach { dose ->
                val dDate = JalaliCalendar.formatShortDate(LocalDate.ofEpochDay(dose.scheduledDateEpochDay), settings.calendarType, isFa)
                val dTime = JalaliCalendar.formatTime(dose.scheduledTime, settings.timeFormat24h, isFa)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$dDate  •  $dTime", style = MaterialTheme.typography.bodyMedium)
                        StatusPill(statusKey = dose.status)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.confirmDeleteTitle) },
            text = { Text(s.confirmDeleteBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.dangerFg,
                        contentColor = Color.White
                    )
                ) {
                    Text(s.deleteMedicineBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancelBtn) }
            }
        )
    }

    if (showRestockDialog) {
        AlertDialog(
            onDismissRequest = { showRestockDialog = false },
            title = { Text(s.restockBtn) },
            text = {
                OutlinedTextField(
                    value = restockAmountStr,
                    onValueChange = { restockAmountStr = it },
                    label = { Text(s.currentStockLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val amt = restockAmountStr.toDoubleOrNull() ?: 0.0
                    if (amt > 0) onRestock(amt)
                    showRestockDialog = false
                }) { Text(s.confirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showRestockDialog = false }) { Text(s.cancelBtn) }
            }
        )
    }
}
