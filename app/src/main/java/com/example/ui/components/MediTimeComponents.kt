package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.MediThemeExtras
import java.io.File

/**
 * Luminous MediTime emblem: gradient orb, precision clock arc, dual capsule & checkmark.
 */
@Composable
fun MediTimeLogo(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val extras = MediThemeExtras
    val arcMint = MaterialTheme.colorScheme.primaryContainer
    val capsuleMain = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(extras.heroBrush)
            .border(1.5.dp, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.17f)) {
            val w = this.size.width
            val h = this.size.height
            drawArc(
                color = arcMint.copy(alpha = 0.9f),
                startAngle = -50f,
                sweepAngle = 245f,
                useCenter = false,
                style = Stroke(width = w * 0.105f, cap = StrokeCap.Round)
            )
            rotate(degrees = -35f) {
                val capW = w * 0.56f
                val capH = h * 0.25f
                val topLeft = Offset((w - capW) / 2f, (h - capH) / 2f)
                drawRoundRect(
                    color = capsuleMain,
                    topLeft = topLeft,
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(capH / 2f, capH / 2f)
                )
            }
            val checkPath = Path().apply {
                moveTo(w * 0.60f, h * 0.72f)
                lineTo(w * 0.73f, h * 0.85f)
                lineTo(w * 0.94f, h * 0.61f)
            }
            drawPath(
                path = checkPath,
                color = arcMint,
                style = Stroke(width = w * 0.115f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun StatusPill(statusKey: String, modifier: Modifier = Modifier) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val (label, targetFg, targetBg) = when (DoseStatus.fromKey(statusKey)) {
        DoseStatus.TAKEN -> Triple(s.statusTaken, extras.successFg, extras.successBg)
        DoseStatus.DUE_NOW -> Triple(s.statusDueNow, extras.warningFg, extras.warningBg)
        DoseStatus.SNOOZED -> Triple(s.statusSnoozed, extras.infoFg, extras.infoBg)
        DoseStatus.MISSED -> Triple(s.statusMissed, extras.dangerFg, extras.dangerBg)
        DoseStatus.SKIPPED -> Triple(s.statusSkipped, extras.neutralFg, extras.neutralBg)
        DoseStatus.UPCOMING -> Triple(
            s.statusUpcoming,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        )
    }

    val fg by animateColorAsState(targetFg, label = "pill_fg")
    val bg by animateColorAsState(targetBg, label = "pill_bg")

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.24f))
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
    val shape = RoundedCornerShape(18.dp)
    if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
        AsyncImage(
            model = File(imagePath),
            contentDescription = MedicineType.fromKey(medicineType).labelEn,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                )
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Medication,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.50f)
            )
        }
    }
}

@Composable
fun OnlineOfflineChip(isOnline: Boolean) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val bg by animateColorAsState(if (isOnline) extras.successBg else extras.warningBg, label = "online_bg")
    val fg by animateColorAsState(if (isOnline) extras.successFg else extras.warningFg, label = "online_fg")
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.24f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isOnline) s.onlineLabel else s.offlineLabel,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ThemeModeQuickChip(
    isDark: Boolean,
    isPersian: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = MediThemeExtras
    val bg by animateColorAsState(
        targetValue = extras.glassSurfaceElevated,
        label = "theme_chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primary,
        label = "theme_chip_fg"
    )
    val label = if (isDark) {
        if (isPersian) "حالت روشن" else "Light Mode"
    } else {
        if (isPersian) "حالت تاریک" else "Dark Mode"
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .testTag("home_theme_toggle_btn"),
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, extras.glassBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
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
    val extras = MediThemeExtras
    val bg by animateColorAsState(
        targetValue = if (seniorMode) MaterialTheme.colorScheme.primary else extras.glassSurfaceElevated,
        label = "senior_chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (seniorMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "senior_chip_fg"
    )
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .testTag("senior_mode_toggle_chip"),
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            1.dp,
            if (seniorMode) MaterialTheme.colorScheme.primary else extras.glassBorder
        ),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = s.seniorModeLabel,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (seniorMode) s.seniorModeLabel else s.standardModeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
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
    val extras = MediThemeExtras
    val status = DoseStatus.fromKey(dose.status)
    val isActionable = status == DoseStatus.UPCOMING || status == DoseStatus.DUE_NOW || status == DoseStatus.SNOOZED
    val formattedTime = JalaliCalendar.formatTime(dose.scheduledTime, is24h, isPersian)
    val amountStr = JalaliCalendar.toLocalizedDigits(
        dose.dosageAmount.toString().removeSuffix(".0"),
        isPersian
    )

    val accentStripeColor: Color = when (status) {
        DoseStatus.DUE_NOW -> extras.warningFg
        DoseStatus.TAKEN -> extras.successFg
        DoseStatus.MISSED -> extras.dangerFg
        DoseStatus.SNOOZED -> extras.infoFg
        DoseStatus.SKIPPED -> extras.neutralFg
        DoseStatus.UPCOMING -> MaterialTheme.colorScheme.primary
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            status == DoseStatus.DUE_NOW && seniorMode -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
            status == DoseStatus.DUE_NOW -> extras.warningBg.copy(alpha = if (extras.isDark) 0.50f else 0.45f)
            else -> extras.glassSurface
        },
        label = "dose_card_container"
    )
    val borderColor by animateColorAsState(
        targetValue = if (status == DoseStatus.DUE_NOW) extras.warningFg else extras.glassBorder,
        label = "dose_card_border"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            .clickable(onClick = onOpenReminder)
            .testTag("dose_card_${dose.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (status == DoseStatus.DUE_NOW) 1.5.dp else 1.dp,
            color = borderColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (status == DoseStatus.DUE_NOW) 3.dp else 1.dp)
    ) {
        Column(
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
                .drawBehind {
                    val barW = 4.dp.toPx()
                    val x = if (isPersian) size.width - barW else 0f
                    drawRect(
                        color = accentStripeColor.copy(alpha = 0.85f),
                        topLeft = Offset(x, 14.dp.toPx()),
                        size = Size(barW, (size.height - 28.dp.toPx()).coerceAtLeast(8.dp.toPx()))
                    )
                }
                .padding(if (seniorMode) 18.dp else 15.dp)
        ) {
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
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(statusKey = dose.status)
                    }

                    Spacer(Modifier.height(5.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (!dose.instructions.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = dose.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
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
            }

            if (isActionable) {
                Spacer(Modifier.height(12.dp))
                if (seniorMode) {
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
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.successFg,
                                contentColor = Color.White
                            )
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
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.btnYesTaken, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onSnooze10,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dose_snooze_btn_${dose.id}"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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
    val extras = MediThemeExtras
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = extras.glassSurface),
        border = BorderStroke(1.dp, extras.glassBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            extras.glassHighlight.copy(alpha = 0.42f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_meds),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tip,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(primaryActionLabel, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(secondaryActionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun WarningBanner(text: String, modifier: Modifier = Modifier) {
    val extras = MediThemeExtras
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = extras.warningBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extras.warningFg.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = extras.warningFg,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = extras.warningBannerText
            )
        }
    }
}
