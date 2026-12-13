package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Snooze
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.ui.components.MedicineThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.theme.MediThemeExtras
import java.io.File

@Composable
fun ReminderAlarmScreen(
    settings: AppSettings,
    dose: DoseRecordEntity?,
    ttsSupported: Boolean,
    lastAnnouncementText: String?,
    onStartAlarmAndVoice: (DoseRecordEntity) -> Unit,
    onStopAlarm: () -> Unit,
    onReplayVoice: (DoseRecordEntity) -> Unit,
    onConfirmTaken: (String) -> Unit,
    onSnooze10: (String) -> Unit,
    onSnooze30: (String) -> Unit,
    onSkip: (String) -> Unit,
    onBack: () -> Unit,
    isAlarmPlaying: Boolean = false,
    fallbackImagePath: String? = null,
    stopAudioOnDispose: Boolean = true,
) {
    BackHandler {
        onStopAlarm()
        onBack()
    }
    val s = LocalAppStrings.current
    val isFa = settings.language == "fa"
    val senior = settings.seniorMode

    LaunchedEffect(dose?.id) {
        if (dose != null && (dose.status == DoseStatus.DUE_NOW.key || dose.status == DoseStatus.SNOOZED.key)) {
            onStartAlarmAndVoice(dose)
        }
    }

    LaunchedEffect(dose?.status) {
        val st = dose?.status
        if (st == DoseStatus.TAKEN.key || st == DoseStatus.SKIPPED.key || st == DoseStatus.SNOOZED.key) {
            onStopAlarm()
        }
    }

    DisposableEffect(stopAudioOnDispose) {
        onDispose {
            if (stopAudioOnDispose) {
                onStopAlarm()
            }
        }
    }

    val extras = MediThemeExtras
    val pulseTransition = rememberInfiniteTransition(label = "alarm_halo")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isAlarmPlaying) 1.16f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val outerPulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isAlarmPlaying) 1.26f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_pulse_scale"
    )
    val haloColor by animateColorAsState(
        targetValue = if (isAlarmPlaying) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        label = "halo_color"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                onStopAlarm()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.cancelBtn)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (isAlarmPlaying) Icons.Filled.NotificationsActive else Icons.Filled.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = s.timeToTakeMedicineTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = {
                    if (isAlarmPlaying) onStopAlarm() else if (dose != null) onStartAlarmAndVoice(dose)
                },
                modifier = Modifier.testTag("reminder_mute_btn")
            ) {
                Icon(
                    imageVector = if (isAlarmPlaying) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isAlarmPlaying) "Mute" else "Replay"
                )
            }
        }

        // Live Alarm Audio Status Pill
        Surface(
            color = if (isAlarmPlaying) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("reminder_audio_status_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isAlarmPlaying) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (isAlarmPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isAlarmPlaying) {
                        if (isFa) "در حال پخش زنگ هشدار..." else "Alarm ringing..."
                    } else {
                        if (isFa) "صدای زنگ متوقف شد" else "Alarm muted / stopped"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isAlarmPlaying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (dose == null) {
            Text(if (isFa) "رکورد نوبت دارو یافت نشد." else "Dose record not found.")
            return@Column
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val resolvedImagePath = dose.medicineImagePath?.takeIf { it.isNotBlank() }
                    ?: fallbackImagePath?.takeIf { it.isNotBlank() }
                val hasRegisteredPhoto = !resolvedImagePath.isNullOrBlank() && File(resolvedImagePath).exists()

                if (hasRegisteredPhoto) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(width = if (senior) 236.dp else 208.dp, height = if (senior) 206.dp else 178.dp)
                                .scale(outerPulseScale)
                                .background(haloColor.copy(alpha = 0.14f), RoundedCornerShape(30.dp))
                        )
                        Box(
                            modifier = Modifier
                                .size(width = if (senior) 224.dp else 196.dp, height = if (senior) 194.dp else 166.dp)
                                .scale(pulseScale)
                                .background(haloColor, RoundedCornerShape(26.dp))
                        )
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(
                                width = if (isAlarmPlaying) 3.dp else 1.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier.testTag("reminder_medicine_photo")
                        ) {
                            AsyncImage(
                                model = File(resolvedImagePath!!),
                                contentDescription = dose.medicineName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = if (senior) 210.dp else 180.dp, height = if (senior) 180.dp else 150.dp)
                                    .clip(RoundedCornerShape(22.dp))
                            )
                        }
                    }
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(if (senior) 160.dp else 132.dp)
                                .scale(outerPulseScale)
                                .background(haloColor.copy(alpha = 0.14f), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(if (senior) 144.dp else 118.dp)
                                .scale(pulseScale)
                                .background(haloColor, CircleShape)
                        )
                        MedicineThumbnail(
                            imagePath = resolvedImagePath,
                            medicineType = dose.medicineType,
                            size = if (senior) 124.dp else 100.dp
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(statusKey = dose.status)
                    if (dose.reminderAttempts > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            val att = JalaliCalendar.formatInt(dose.reminderAttempts, isFa)
                            val maxAtt = JalaliCalendar.formatInt(settings.maxReminderAttempts, isFa)
                            Text(
                                text = if (isFa) "یادآور $att از $maxAtt" else "Attempt $att/$maxAtt",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = dose.medicineName,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                val amtStr = JalaliCalendar.toLocalizedDigits(dose.dosageAmount.toString().removeSuffix(".0"), isFa)
                val timeStr = JalaliCalendar.formatTime(dose.scheduledTime, settings.timeFormat24h, isFa)
                Text(
                    text = "$amtStr ${dose.dosageUnit}  •  $timeStr",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                val delayMin = ((System.currentTimeMillis() - dose.scheduledAtMillis) / 60_000L).toInt()
                if (delayMin >= 2 && dose.status == DoseStatus.DUE_NOW.key) {
                    val delayStr = JalaliCalendar.formatInt(delayMin, isFa)
                    Text(
                        text = if (isFa) "$delayStr دقیقه از زمان نوبت گذشته است" else "$delayStr min past scheduled time",
                        style = MaterialTheme.typography.labelLarge,
                        color = extras.warningFg,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!dose.instructions.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = dose.instructions,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onReplayVoice(dose) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reminder_voice_replay_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(s.btnSpeakNow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isAlarmPlaying) onStopAlarm() else onStartAlarmAndVoice(dose)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reminder_alarm_toggle_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isAlarmPlaying) Icons.AutoMirrored.Filled.VolumeOff else Icons.Filled.Alarm,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isAlarmPlaying) {
                                if (isFa) "قطع زنگ" else "Stop Ring"
                            } else {
                                if (isFa) "پخش زنگ" else "Ring Again"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!ttsSupported && lastAnnouncementText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = lastAnnouncementText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Primary Intake Actions
        Button(
            onClick = {
                onConfirmTaken(dose.id)
                onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (senior) 68.dp else 58.dp)
                .testTag("alarm_taken_btn"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = extras.successFg,
                contentColor = Color.White
            )
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = s.btnYesTaken,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    onSnooze10(dose.id)
                    onBack()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = if (senior) 62.dp else 54.dp)
                    .testTag("alarm_snooze10_btn"),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Snooze, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = s.btnSnooze10,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = {
                    onSnooze30(dose.id)
                    onBack()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = if (senior) 62.dp else 54.dp)
                    .testTag("alarm_snooze30_btn"),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Snooze, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = s.btnSnooze30,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedButton(
            onClick = {
                onSkip(dose.id)
                onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (senior) 60.dp else 52.dp)
                .testTag("alarm_skip_btn"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.dangerFg),
            border = BorderStroke(1.dp, extras.dangerFg.copy(alpha = 0.55f))
        ) {
            Icon(Icons.Filled.Close, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.btnCannotTakeNow,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
