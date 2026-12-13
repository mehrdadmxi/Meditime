package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.FrequencyType
import com.example.data.local.LocalJsonCodec
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import java.time.LocalDate

@Composable
fun MedicinesScreen(
    settings: AppSettings,
    medicines: List<MedicineEntity>,
    onAddMedicine: () -> Unit,
    onOpenDetails: (String) -> Unit,
    onToggleActive: (String) -> Unit,
    onLoadDemoData: () -> Unit,
    onClearDemoData: () -> Unit,
) {
    val s = LocalAppStrings.current
    val isFa = settings.language == "fa"
    val senior = settings.seniorMode

    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, ACTIVE, PAUSED

    val filtered = remember(medicines, query, filterMode) {
        medicines.filter { med ->
            val matchesFilter = when (filterMode) {
                "ACTIVE" -> med.isActive
                "PAUSED" -> !med.isActive
                else -> true
            }
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                med.name.lowercase().contains(q) ||
                (med.brand?.lowercase()?.contains(q) == true) ||
                (med.activeIngredient?.lowercase()?.contains(q) == true)
            matchesFilter && matchesQuery
        }
    }

    val hasDemo = medicines.any { it.isDemo }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = s.navMedicines,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAddMedicine,
                modifier = Modifier.fillMaxWidth().heightIn(min = if (senior) 56.dp else 48.dp).testTag("meds_add_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(s.addNewMedicineBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(s.searchMedicinesHint) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("meds_search_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "ALL",
                    onClick = { filterMode = "ALL" },
                    label = { Text(s.filterAll) }
                )
                FilterChip(
                    selected = filterMode == "ACTIVE",
                    onClick = { filterMode = "ACTIVE" },
                    label = { Text(s.filterActive) }
                )
                FilterChip(
                    selected = filterMode == "PAUSED",
                    onClick = { filterMode = "PAUSED" },
                    label = { Text(s.filterPaused) }
                )
            }
        }

        if (hasDemo) {
            item {
                val extras = MediThemeExtras
                Surface(
                    color = extras.infoBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, extras.infoFg.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = s.demoDisclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onClearDemoData,
                            modifier = Modifier.testTag("clear_demo_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = s.clearDemoData, tint = extras.infoFg)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = s.emptyMedicinesTitle,
                    tip = s.emptyMedicinesTip,
                    primaryActionLabel = s.addNewMedicineBtn,
                    onPrimaryAction = onAddMedicine,
                    secondaryActionLabel = if (!hasDemo) s.loadDemoData else null,
                    onSecondaryAction = if (!hasDemo) onLoadDemoData else null,
                )
            }
        } else {
            items(filtered, key = { it.id }) { med ->
                MedicineListCard(
                    med = med,
                    isPersian = isFa,
                    is24h = settings.timeFormat24h,
                    seniorMode = senior,
                    onClick = { onOpenDetails(med.id) },
                    onToggleActive = { onToggleActive(med.id) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun MedicineListCard(
    med: MedicineEntity,
    isPersian: Boolean,
    is24h: Boolean,
    seniorMode: Boolean,
    onClick: () -> Unit,
    onToggleActive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val typeEnum = MedicineType.fromKey(med.type)
    val freqEnum = FrequencyType.fromKey(med.frequencyType)
    val times = LocalJsonCodec.decodeScheduleEntries(med.scheduleEntriesJson)
    val scheduleText = if (freqEnum == FrequencyType.AS_NEEDED) {
        if (isPersian) freqEnum.labelFa else freqEnum.labelEn
    } else {
        times.joinToString(" • ") { JalaliCalendar.formatTime(it.time, is24h, isPersian) }
            .ifBlank { if (isPersian) freqEnum.labelFa else freqEnum.labelEn }
    }
    val lowStock = med.stockQuantity <= med.refillThreshold && med.refillThreshold > 0
    val expiredOrSoon = med.expirationEpochDay != null && med.expirationEpochDay <= LocalDate.now().plusDays(7).toEpochDay()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("medicine_card_${med.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedicineThumbnail(
                    imagePath = med.imagePath,
                    medicineType = med.type,
                    size = if (seniorMode) 72.dp else 56.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = med.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (med.isDemo) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = s.demoBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val typeLabel = if (isPersian) typeEnum.labelFa else typeEnum.labelEn
                    val strengthPart = med.strength?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    Text(
                        text = "$typeLabel$strengthPart",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = scheduleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onToggleActive,
                    modifier = Modifier.testTag("toggle_med_active_${med.id}")
                ) {
                    Icon(
                        imageVector = if (med.isActive) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (med.isActive) s.pauseMedicineBtn else s.resumeMedicineBtn,
                        tint = if (med.isActive) extras.warningFg else extras.successFg
                    )
                }
            }

            if (lowStock) {
                Spacer(Modifier.height(8.dp))
                WarningBanner(text = s.lowStockWarning)
            }
            if (expiredOrSoon) {
                Spacer(Modifier.height(6.dp))
                WarningBanner(text = s.expiredWarning)
            }
        }
    }
}
