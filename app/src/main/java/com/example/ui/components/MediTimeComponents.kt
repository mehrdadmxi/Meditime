package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.MedicineType
import com.example.ui.theme.MediGreenPrimary
import com.example.ui.theme.MediGreenPrimaryContainer
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.StatusNeutral
import com.example.ui.theme.StatusNeutralBg
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import java.io.File

/**
 * Minimalist MediTime emblem: medicine capsule + clock arc + checkmark.
 */
@Composable
fun MediTimeLogo(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = MediGreenPrimary,
        shadowElevation = 2.dp
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = this.size.width
            val h = this.size.height
            // Subtle clock outer arc
            drawArc(
                color = Color(0xFFA7F3D0),
                startAngle = -55f,
                sweepAngle = 250f,
                useCenter = false,
                style = Stroke(width = w * 0.1f, cap = StrokeCap.Round)
            )
            // Capsule tilted at center
            rotate(degrees = -35f) {
                val capW = w * 0.56f
                val capH = h * 0.25f
                val topLeft = Offset((w - capW) / 2f, (h - capH) / 2f)
                drawRoundRect(
                    color = Color.White,
                    topLeft = topLeft,
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(capH / 2f, capH / 2f)
                )
            }
            // Subtle checkmark bottom-right
            val checkPath = Path().apply {
                moveTo(w * 0.62f, h * 0.72f)
                lineTo(w * 0.74f, h * 0.84f)
                lineTo(w * 0.92f, h * 0.62f)
            }
            drawPath(
                path = checkPath,
                color = Color(0xFFA7F3D0),
                style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun StatusPill(statusKey: String, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val (label, fg, bg) = when (DoseStatus.fromKey(statusKey)) {
        DoseStatus.TAKEN -> Triple(s.statusTaken, StatusSuccess, StatusSuccessBg)
        DoseStatus.DUE_NOW -> Triple(s.statusDueNow, StatusWarning, StatusWarningBg)
        DoseStatus.SNOOZED -> Triple(s.statusSnoozed, StatusInfo, StatusInfoBg)
        DoseStatus.MISSED -> Triple(s.statusMissed, StatusDanger, StatusDangerBg)
        DoseStatus.SKIPPED -> Triple(s.statusSkipped, StatusNeutral, StatusNeutralBg)
        DoseStatus.UPCOMING -> Triple(s.statusUpcoming, MediGreenPrimary, MediGreenPrimaryContainer)
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MedicineThumbnail(
    imagePath: String?,
    medicineType: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
        AsyncImage(
            model = File(imagePath),
            contentDescription = MedicineType.fromKey(medicineType).labelEn,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Medication,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

@Composable
fun OnlineOfflineChip(isOnline: Boolean) {
    val s = LocalAppStrings.current
    Surface(
        color = if (isOnline) StatusSuccessBg else StatusWarningBg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = null,
                tint = if (isOnline) StatusSuccess else StatusWarning,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isOnline) s.onlineLabel else s.offlineLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (isOnline) StatusSuccess else StatusWarning,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SeniorModeQuickChip(
    seniorMode: Boolean,
    onToggle: () -> Unit,
) {
    val s = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .testTag("senior_mode_toggle_chip"),
        color = if (seniorMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            1.dp,
            if (seniorMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = s.seniorModeLabel,
                tint = if (seniorMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (seniorMode) s.seniorModeLabel else s.standardModeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (seniorMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DoseCard(
    dose: DoseRecordEntity,
    seniorMode: Boolean,
    is24h: Boolean,
    isPersian: Boolean,
    onOpenReminder: () -> Unit,
    onMarkTaken: () -> Unit,
    onSnooze10: () -> Unit,
    onSkip: () -> Unit,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalAppStrings.current
    val status = DoseStatus.fromKey(dose.status)
    val isActionable = status == DoseStatus.UPCOMING || status == DoseStatus.DUE_NOW || status == DoseStatus.SNOOZED
    val formattedTime = JalaliCalendar.formatTime(dose.scheduledTime, is24h, isPersian)
    val amountStr = JalaliCalendar.toLocalizedDigits(
        dose.dosageAmount.toString().removeSuffix(".0"),
        isPersian
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenReminder)
            .testTag("dose_card_${dose.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (status == DoseStatus.DUE_NOW && seniorMode) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (status == DoseStatus.DUE_NOW) 2.dp else 1.dp,
            color = if (status == DoseStatus.DUE_NOW) StatusWarning else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(if (seniorMode) 18.dp else 14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedicineThumbnail(
                    imagePath = dose.medicineImagePath,
                    medicineType = dose.medicineType,
                    size = if (seniorMode) 76.dp else 56.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dose.medicineName,
                            style = if (seniorMode) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(statusKey = dose.status)
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (seniorMode) 20.dp else 16.dp)
                        )
                        Text(
                            text = "$formattedTime  •  $amountStr ${dose.dosageUnit}",
                            style = if (seniorMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!dose.instructions.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = dose.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.testTag("dose_speak_btn_${dose.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = s.btnSpeakNow,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (isActionable) {
                Spacer(Modifier.height(12.dp))
                if (seniorMode) {
                    // Simple oversized Yes / No buttons for elderly accessibility
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onMarkTaken,
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 58.dp)
                                .testTag("dose_taken_btn_${dose.id}"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = s.btnYesTaken,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 58.dp)
                                .testTag("dose_skip_btn_${dose.id}"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = s.btnSkipShort,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onMarkTaken,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dose_taken_btn_${dose.id}"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.btnYesTaken, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onSnooze10,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dose_snooze_btn_${dose.id}"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isPersian) "۱۰ دقیقه" else "10m",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    tip: String,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_meds),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tip,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(primaryActionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(secondaryActionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun WarningBanner(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StatusWarningBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = StatusWarning,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF78350F)
            )
        }
    }
}
