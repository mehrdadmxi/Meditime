package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.core.auth.isFirebaseConfigured
import com.example.core.auth.onGoogleSignInClicked
import com.example.core.auth.signOutFromMediTime
import com.example.core.calendar.JalaliCalendar
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.AppSettings
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FamilyProfileEntity
import com.example.data.local.FamilyRole
import com.example.data.local.ReminderEventEntity
import com.example.data.remote.CloudCaregiverAlert
import com.example.ui.components.WarningBanner
import com.example.ui.theme.MediThemeExtras
import com.example.ui.viewmodel.CloudSyncUiState
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyScreen(
    settings: AppSettings,
    profiles: List<FamilyProfileEntity>,
    allTodayDoses: List<DoseRecordEntity>,
    caregiverAlerts: List<ReminderEventEntity>,
    cloudUser: FirebaseUser?,
    cloudSyncState: CloudSyncUiState,
    cloudCaregiverAlerts: List<CloudCaregiverAlert>,
    newProfileId: () -> String,
    onSelectActiveProfile: (String) -> Unit,
    onSaveProfile: (FamilyProfileEntity) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSaveAvatarImage: suspend (android.net.Uri, String) -> String?,
    onSyncCloudNow: () -> Unit,
    onAcknowledgeCloudAlert: (String) -> Unit = {},
) {
    val s = LocalAppStrings.current
    val extras = MediThemeExtras
    val isFa = settings.language == "fa"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var editingProfile by remember { mutableStateOf<FamilyProfileEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val firebaseReady = remember(context) { isFirebaseConfigured(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.familyTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_family_member_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "عضو جدید" else "Add", maxLines = 1)
                }
            }
        }

        // Local Profiles List
        items(profiles, key = { it.id }) { profile ->
            val isActive = profile.id == settings.activeProfileId
            val memberDoses = allTodayDoses.filter { it.profileId == profile.id }
            val takenCount = memberDoses.count { it.status == DoseStatus.TAKEN.key }
            val pendingCount = memberDoses.count {
                it.status == DoseStatus.UPCOMING.key || it.status == DoseStatus.DUE_NOW.key || it.status == DoseStatus.SNOOZED.key
            }
            val missedCount = memberDoses.count { it.status == DoseStatus.MISSED.key }
            val roleEnum = FamilyRole.fromKey(profile.role)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .clickable { onSelectActiveProfile(profile.id) }
                    .testTag("family_profile_card_${profile.id}"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) extras.activeCardSurface else extras.glassSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) MaterialTheme.colorScheme.primary else extras.glassBorder
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 2.dp else 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatar(avatarPath = profile.avatarPath)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isActive) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Active",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isFa) roleEnum.labelFa else roleEnum.labelEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val syncedCloud = profile.isSynced && cloudUser != null
                            Surface(
                                color = if (syncedCloud) extras.successBg else extras.warningBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    (if (syncedCloud) extras.successFg else extras.warningFg).copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    text = if (syncedCloud) s.cloudSyncedBadge else s.localOnlyProfileBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (syncedCloud) extras.successFg else extras.warningFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        IconButton(onClick = { editingProfile = profile }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit")
                        }
                        if (profiles.size > 1) {
                            IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = extras.dangerFg)
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${s.completedDoses}: ${JalaliCalendar.formatInt(takenCount, isFa)}/${JalaliCalendar.formatInt(memberDoses.size, isFa)}")
                        Text("${s.pendingDoses}: ${JalaliCalendar.formatInt(pendingCount, isFa)}", color = extras.warningFg)
                        Text("${s.missedDoses}: ${JalaliCalendar.formatInt(missedCount, isFa)}", color = extras.dangerFg)
                    }
                }
            }
        }

        // Caregiver Overdue Alerts
        item {
            Text(s.caregiverAlertsTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        if (caregiverAlerts.isEmpty() && cloudCaregiverAlerts.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = extras.glassSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, extras.glassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isFa) "هیچ هشدار مراقب عقب‌افتاده‌ای ثبت نشده است." else "No overdue caregiver alerts recorded.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            items(caregiverAlerts, key = { it.id }) { alert ->
                WarningBanner(text = alert.message)
            }
            items(cloudCaregiverAlerts, key = { "cloud_${it.id}" }) { cloudAlert ->
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = extras.glassSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, extras.warningFg.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${cloudAlert.profileName}: ${cloudAlert.medicineName} (${cloudAlert.scheduledTime})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (cloudAlert.status == "ACKNOWLEDGED") {
                                    if (isFa) "تأیید شده توسط مراقب" else "Acknowledged"
                                } else {
                                    if (isFa) "هشدار ابری مراقب" else "Cloud Overdue Alert"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (cloudAlert.status == "ACKNOWLEDGED") extras.successFg else extras.warningFg
                            )
                        }
                        if (cloudAlert.status != "ACKNOWLEDGED" && cloudAlert.id.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onAcknowledgeCloudAlert(cloudAlert.id) },
                                modifier = Modifier.testTag("ack_cloud_alert_${cloudAlert.id}")
                            ) {
                                Text(s.confirmBtn)
                            }
                        }
                    }
                }
            }
        }

        // Optional Firebase Cloud Sync Section (Auth-gated behind Google Sign-In)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = extras.glassSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(1.dp, extras.glassBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (cloudUser != null) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = if (cloudUser != null) extras.successFg else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(s.cloudSyncSectionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Text(s.cloudSyncSignInPrompt, style = MaterialTheme.typography.bodyMedium)

                    if (!firebaseReady) {
                        WarningBanner(
                            text = if (isFa) {
                                "پیکربندی Firebase در این فایل APK یافت نشد (فایل google-services.json وجود ندارد). برای فعال شدن ورود با گوگل، نسخه ساخته شده با فایل google-services.json و کلید امضای هم‌خوان را نصب کنید."
                            } else {
                                "Firebase is not configured in this APK build (missing google-services.json). Build with google-services.json and the matching signing keystore to enable Google Sign-In."
                            }
                        )
                    }

                    authError?.let { err ->
                        WarningBanner(text = err)
                    }

                    if (cloudUser == null) {
                        Button(
                            onClick = {
                                isSigningIn = true
                                authError = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        authError = null
                                        onSyncCloudNow()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authError = msg
                                    },
                                    scope = scope,
                                    isPersian = isFa,
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            enabled = !isSigningIn && firebaseReady,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("google_signin_btn")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(s.signInWithGoogleBtn)
                            }
                        }
                    } else {
                        Text(
                            text = "${cloudUser.displayName ?: "Google User"} (${cloudUser.email.orEmpty()})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )

                        when (cloudSyncState) {
                            CloudSyncUiState.Idle -> Unit
                            CloudSyncUiState.Syncing -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text(if (isFa) "در حال همگام‌سازی با Firestore..." else "Syncing with Firestore...")
                                }
                            }
                            is CloudSyncUiState.Success -> {
                                Text(
                                    text = if (isFa) {
                                        "${JalaliCalendar.formatInt(cloudSyncState.syncedItems, true)} مورد با ابر همگام‌سازی شد."
                                    } else {
                                        "Synced ${cloudSyncState.syncedItems} records to cloud."
                                    },
                                    color = extras.successFg,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            is CloudSyncUiState.Error -> {
                                WarningBanner(text = cloudSyncState.message)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncCloudNow,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cloud_sync_now_btn"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(s.syncNowBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    authError = null
                                    signOutFromMediTime(credentialManager, scope)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("google_signout_btn"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(s.signOutBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingProfile != null) {
        val target = editingProfile
        FamilyMemberEditorDialog(
            isPersian = isFa,
            initial = target,
            onSaveAvatarImage = onSaveAvatarImage,
            onDismiss = {
                showAddDialog = false
                editingProfile = null
            },
            onSave = { name, role, avatarPath, alertsEnabled, consentGranted ->
                onSaveProfile(
                    FamilyProfileEntity(
                        id = target?.id ?: newProfileId(),
                        name = name,
                        role = role.key,
                        avatarPath = avatarPath,
                        caregiverAlertsEnabled = alertsEnabled,
                        consentGranted = consentGranted,
                        isSynced = false,
                        createdAt = target?.createdAt ?: System.currentTimeMillis(),
                    )
                )
                showAddDialog = false
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileAvatar(avatarPath: String?) {
    if (!avatarPath.isNullOrBlank() && File(avatarPath).exists()) {
        AsyncImage(
            model = File(avatarPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun FamilyMemberEditorDialog(
    isPersian: Boolean,
    initial: FamilyProfileEntity?,
    onSaveAvatarImage: suspend (android.net.Uri, String) -> String?,
    onDismiss: () -> Unit,
    onSave: (String, FamilyRole, String?, Boolean, Boolean) -> Unit,
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var role by remember { mutableStateOf(initial?.let { FamilyRole.fromKey(it.role) } ?: FamilyRole.FAMILY_MEMBER) }
    var avatarPath by remember { mutableStateOf(initial?.avatarPath) }
    var caregiverAlerts by remember { mutableStateOf(initial?.caregiverAlertsEnabled ?: true) }
    var consentGranted by remember { mutableStateOf(initial?.consentGranted ?: false) }
    var nameError by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = onSaveAvatarImage(uri, "avatar")
                if (saved != null) avatarPath = saved
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) s.addFamilyMemberBtn else if (isPersian) "ویرایش عضو خانواده" else "Edit Family Member") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileAvatar(avatarPath)
                    OutlinedButton(onClick = {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(s.pickFromGallery)
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(if (isPersian) "لطفاً نام عضو را وارد کنید" else "Please enter member name") }
                    } else null,
                    label = { Text(if (isPersian) "نام عضو" else "Member Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("family_member_name_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FamilyRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text(if (isPersian) r.labelFa else r.labelEn) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isPersian) "اعلان تأخیر به مراقب" else "Caregiver Overdue Alerts", modifier = Modifier.weight(1f))
                    Switch(checked = caregiverAlerts, onCheckedChange = { caregiverAlerts = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPersian) "رضایت صریح اشتراک اطلاعات دارو" else "Explicit Consent for Caregiver Sharing",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = consentGranted, onCheckedChange = { consentGranted = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                    } else {
                        onSave(name.trim(), role, avatarPath, caregiverAlerts && consentGranted, consentGranted)
                    }
                },
                modifier = Modifier.testTag("save_family_member_btn")
            ) {
                Text(s.confirmBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancelBtn) }
        }
    )
}
