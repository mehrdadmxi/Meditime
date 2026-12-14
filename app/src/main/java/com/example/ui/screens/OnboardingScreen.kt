package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsActive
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.reminder.DoseScheduler
import com.example.ui.components.MediTimeLogo
import com.example.ui.components.ThemeModeQuickChip
import com.example.ui.theme.MediThemeExtras

@Composable
fun OnboardingScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onAddFirstMedicine: () -> Unit,
    onLoadDemoAndFinish: () -> Unit,
    onFinish: () -> Unit,
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val isFa = settings.language == "fa"
    var step by remember { mutableIntStateOf(0) }
    var notifGranted by remember { mutableStateOf(DoseScheduler.hasNotificationPermission(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
        onUpdateSettings { it.copy(notificationsEnabled = granted) }
    }

    val animatedStepProgress by animateFloatAsState(
        targetValue = (step + 1) / 6f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "onboarding_progress"
    )

    val extras = MediThemeExtras
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar with progress + Skip
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MediTimeLogo(size = 40.dp)
                        Text(
                            text = "MediTime",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeModeQuickChip(
                            isDark = extras.isDark,
                            isPersian = isFa,
                            onToggle = {
                                val nextMode = if (extras.isDark) "light" else "dark"
                                onUpdateSettings { it.copy(themeMode = nextMode) }
                            }
                        )
                        TextButton(
                            onClick = onFinish,
                            modifier = Modifier.testTag("onboarding_skip_btn")
                        ) {
                            Text(s.onboardingSkip)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { animatedStepProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = JalaliCalendar.toLocalizedDigits("${step + 1} / 6", isFa),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(20.dp))

            // Step Body (Frosted Glass Card)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = extras.glassSurface),
                border = BorderStroke(1.dp, extras.glassBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                    },
                    label = "onboarding_step"
                ) { currentStep ->
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    extras.glassHighlight.copy(alpha = 0.40f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(22.dp)
                ) {
                    when (currentStep) {
                        0 -> {
                            Image(
                                painter = painterResource(id = R.drawable.img_onboarding_care),
                                contentDescription = "MediTime",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = if (isFa) "به MediTime خوش آمدید" else "Welcome to MediTime",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isFa) {
                                    "دستیار هوشمند مدیریت دارو، یادآوری دقیق نوبت‌ها، حالت سالمند با صدای راهنما و مراقبت خانوادگی. تمام داده‌ها به صورت محلی و بدون نیاز به ثبت‌نام کار می‌کنند."
                                } else {
                                    "Your smart medicine reminder with timely alarms, Senior Mode voice guidance, and family care profiles. Works locally without requiring an account."
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        1 -> {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (isFa) "انتخاب زبان و تقویم" else "Choose Language & Calendar",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(Modifier.height(14.dp))
                            SelectionOptionCard(
                                title = "فارسی (پیش‌فرض • تقویم شمسی و راست‌به‌چپ)",
                                selected = settings.language == "fa",
                                onClick = {
                                    onUpdateSettings { it.copy(language = "fa", calendarType = "jalali") }
                                },
                                testTag = "onboarding_lang_fa"
                            )
                            Spacer(Modifier.height(10.dp))
                            SelectionOptionCard(
                                title = "English (Gregorian Calendar • LTR)",
                                selected = settings.language == "en",
                                onClick = {
                                    onUpdateSettings { it.copy(language = "en", calendarType = "gregorian") }
                                },
                                testTag = "onboarding_lang_en"
                            )
                        }
                        2 -> {
                            Icon(
                                imageVector = Icons.Filled.AccessibilityNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (isFa) "انتخاب حالت نمایش" else "Choose Interface Mode",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(Modifier.height(14.dp))
                            SelectionOptionCard(
                                title = if (isFa) "حالت استاندارد — کامل و مدرن" else "Standard Mode — Full & Compact",
                                selected = !settings.seniorMode,
                                onClick = { onUpdateSettings { it.copy(seniorMode = false) } },
                                testTag = "onboarding_mode_standard"
                            )
                            Spacer(Modifier.height(10.dp))
                            SelectionOptionCard(
                                title = if (isFa) "حالت سالمند — متن درشت، دکمه‌های بزرگ بله/خیر و صدای راهنما" else "Senior Mode — Extra-large text, Yes/No buttons & voice readout",
                                selected = settings.seniorMode,
                                onClick = { onUpdateSettings { it.copy(seniorMode = true, voiceEnabled = true) } },
                                testTag = "onboarding_mode_senior"
                            )
                        }
                        3 -> {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (isFa) "فعال‌سازی اعلان‌های دارو" else "Enable Medication Notifications",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isFa) {
                                    "برای نمایش یادآورهای زمان مصرف دارو در نوار اعلان و روی صفحه، مجوز اعلان را فعال کنید."
                                } else {
                                    "Allow MediTime to send high-priority medication alerts when a scheduled dose is due."
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(16.dp))
                            if (notifGranted) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(if (isFa) "مجوز اعلان فعال است" else "Notifications are enabled")
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            notifGranted = true
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("onboarding_notif_btn")
                                ) {
                                    Text(if (isFa) "فعال‌سازی اعلان‌ها" else "Enable Notifications")
                                }
                            }
                        }
                        4 -> {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (isFa) "تنظیمات یادآور پس‌زمینه" else "Background Reminder Reliability",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = s.backgroundLimitNote,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(12.dp))
                            val exactOk = DoseScheduler.canScheduleExactAlarms(context)
                            if (!exactOk) {
                                OutlinedButton(
                                    onClick = { DoseScheduler.openExactAlarmSettings(context) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(if (isFa) "باز کردن تنظیمات آلارم دقیق" else "Allow Exact Alarms")
                                }
                            } else {
                                Text(
                                    text = if (isFa) "مجوز آلارم دقیق در دسترس است." else "Exact alarm scheduling is available.",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Filled.Medication,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (isFa) "افزودن اولین دارو" else "Add Your First Medicine",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isFa) {
                                    "می‌توانید همین الان اولین داروی خود را ثبت کنید یا با داده‌های آزمایشی محیط برنامه را امتحان کنید."
                                } else {
                                    "Register your first medication now, or load sample demo records to explore MediTime right away."
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = onAddFirstMedicine,
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("onboarding_add_first_med")
                            ) {
                                Text(s.addNewMedicineBtn)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onLoadDemoAndFinish,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("onboarding_load_demo")
                            ) {
                                Text(s.loadDemoData)
                            }
                        }
                    }
                }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Footer Navigation
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text(
                            text = if (isFa) "قبلی" else "Back",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = {
                        if (step < 5) step++ else onFinish()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 52.dp)
                        .testTag("onboarding_next_btn")
                ) {
                    Text(
                        text = if (step < 5) s.onboardingNext else s.onboardingFinish,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionOptionCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
