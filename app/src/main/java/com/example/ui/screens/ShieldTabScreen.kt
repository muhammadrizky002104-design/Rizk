package com.example.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PhoneLocked
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ai.AiVoiceTone
import com.example.data.cloud.UserProfile
import com.example.data.cloud.WhitelistEntry
import com.example.data.local.LocalScreenedCallEntity
import com.example.data.local.UnknownCallMode
import com.example.service.AiCallResponderManager
import com.example.service.DeviceContactsHelper
import com.example.service.DndPolicyManager
import com.example.service.GateShieldCallScreeningService
import com.example.service.WhatsAppCallGuardService
import com.example.ui.UiState
import com.example.ui.components.ApkDownloadCard
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldPrimary
import com.example.util.NotificationHelper
import com.example.util.PhoneNumberUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShieldTabScreen(
    userProfileState: UiState<UserProfile?>,
    whitelistState: UiState<List<WhitelistEntry>>,
    localCalls: List<LocalScreenedCallEntity>,
    isGeneratingAiScript: Boolean,
    onUpdateSettings: (
        autoBlockUnknown: Boolean,
        silentModeNoNotif: Boolean,
        dndProtectWhatsApp: Boolean,
        realtimeTagAlerts: Boolean,
        unknownCallMode: UnknownCallMode,
        aiAnswerScript: String,
        blockUnknownWhatsApp: Boolean
    ) -> Unit,
    onGenerateAiScript: (
        tone: AiVoiceTone,
        autoBlockUnknown: Boolean,
        silentModeNoNotif: Boolean,
        dndProtectWhatsApp: Boolean,
        realtimeTagAlerts: Boolean,
        unknownCallMode: UnknownCallMode,
        blockUnknownWhatsApp: Boolean
    ) -> Unit,
    onAddWhitelist: (rawPhone: String, label: String) -> Unit,
    onRemoveWhitelist: (phoneKey: String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCallScreeningRole by remember { mutableStateOf(GateShieldCallScreeningService.isCallScreeningRoleHeld(context)) }
    var hasContactsPerm by remember { mutableStateOf(DeviceContactsHelper.hasContactsPermission(context)) }
    var hasDndAccess by remember { mutableStateOf(DndPolicyManager.isDndAccessGranted(context)) }
    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var hasAnswerCallsPerm by remember { mutableStateOf(AiCallResponderManager.hasAnswerCallPermission(context)) }
    var hasWhatsAppNotifAccess by remember { mutableStateOf(WhatsAppCallGuardService.isNotificationListenerEnabled(context)) }
    var hasPhoneStatePerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        )
    }

    var showWhitelistDialog by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        hasCallScreeningRole = GateShieldCallScreeningService.isCallScreeningRoleHeld(context)
        hasContactsPerm = DeviceContactsHelper.hasContactsPermission(context)
        hasDndAccess = DndPolicyManager.isDndAccessGranted(context)
        hasNotifPerm = NotificationHelper.hasNotificationPermission(context)
        hasAnswerCallsPerm = AiCallResponderManager.hasAnswerCallPermission(context)
        hasWhatsAppNotifAccess = WhatsAppCallGuardService.isNotificationListenerEnabled(context)
        hasPhoneStatePerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshPermissions()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
    }

    val profile = (userProfileState as? UiState.Success)?.data
    val autoBlock = profile?.autoBlockUnknown ?: true
    val silentNoNotif = profile?.silentModeNoNotif ?: true
    val dndProtectWhatsApp = profile?.dndProtectWhatsApp ?: true
    val realtimeAlerts = profile?.realtimeTagAlerts ?: true
    val unknownCallMode = UnknownCallMode.fromRaw(profile?.unknownCallMode)
    val savedAiScript = profile?.aiAnswerScript?.ifBlank { AiCallResponderManager.DEFAULT_AI_SCRIPT }
        ?: AiCallResponderManager.DEFAULT_AI_SCRIPT
    val blockUnknownWhatsApp = profile?.blockUnknownWhatsApp ?: false

    var aiScriptDraft by remember(savedAiScript) { mutableStateOf(savedAiScript) }
    var isSpeakingPreview by remember { mutableStateOf(false) }

    val blockedCount = localCalls.count { it.action == "BLOCKED_SILENT" || it.action == "BLOCKED_WHATSAPP_SILENT" }
    val aiAnsweredCount = localCalls.count { it.action == "AI_ANSWERED_CELLULAR" }
    val savedAllowedCount = localCalls.count { it.action == "ALLOWED_CONTACT" || it.action == "ALLOWED_WHITELIST" }
    val whitelistItems = (whitelistState as? UiState.Success)?.data.orEmpty()

    val isFullyProtected = hasCallScreeningRole && hasContactsPerm && (autoBlock || unknownCallMode != UnknownCallMode.ALLOW)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(182.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = 1.dp,
                        color = (if (isFullyProtected) EmeraldPrimary else MaterialTheme.colorScheme.secondary).copy(alpha = 0.45f),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_shield_hero_1796438131172),
                    contentDescription = "Status Perisai GateShield",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE60B111E), Color(0x880B111E))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (isFullyProtected) EmeraldPrimary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = when {
                                        !isFullyProtected -> "PERLU IZIN PENYARING"
                                        unknownCallMode == UnknownCallMode.AI_VOICE_ANSWER -> "MODE SUARA AI AKTIF"
                                        else -> "PERISAI AKTIF • SENYAP"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFullyProtected) EmeraldPrimary else CyanSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = (if (blockUnknownWhatsApp) Color(0xFF7C2D12) else Color(0xFF14532D)).copy(alpha = 0.75f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (blockUnknownWhatsApp) "WA ASING DIBLOKIR" else "WHATSAPP AMAN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (blockUnknownWhatsApp) Color(0xFFFDBA74) else Color(0xFF86EFAC),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = when {
                                    !isFullyProtected -> "Aktifkan Penyaring Panggilan Sistem"
                                    unknownCallMode == UnknownCallMode.AI_VOICE_ANSWER -> "Telepon Asing Dijawab Suara AI Otomatis"
                                    else -> "Nomor Tidak Dikenal Diblokir Tanpa Notifikasi"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Kontak tersimpan selalu lolos. Suara AI hanya untuk telepon biasa.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatPill(label = "Diblokir", value = blockedCount.toString())
                            StatPill(label = "Dijawab AI", value = aiAnsweredCount.toString())
                            StatPill(label = "Kontak Lolos", value = savedAllowedCount.toString())
                        }
                    }
                }
            }
        }

        // Mode Penanganan Telepon Seluler Asing + Suara AI Otomatis (Bukan WhatsApp)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Penanganan Telepon Biasa (Nomor Asing)",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Hanya berlaku untuk telepon seluler biasa (bukan WhatsApp).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnknownCallMode.entries.forEach { mode ->
                            FilterChip(
                                selected = unknownCallMode == mode,
                                onClick = {
                                    onUpdateSettings(
                                        mode != UnknownCallMode.ALLOW,
                                        silentNoNotif,
                                        dndProtectWhatsApp,
                                        realtimeAlerts,
                                        mode,
                                        aiScriptDraft,
                                        blockUnknownWhatsApp
                                    )
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Kalimat Suara AI Penjawab Otomatis",
                                style = MaterialTheme.typography.titleMedium
                            )

                            OutlinedTextField(
                                value = aiScriptDraft,
                                onValueChange = { aiScriptDraft = it.take(280) },
                                label = { Text("Pesan suara AI (telepon biasa)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_voice_script_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        isSpeakingPreview = true
                                        AiCallResponderManager.speakPreview(context, aiScriptDraft) {
                                            isSpeakingPreview = false
                                        }
                                    },
                                    enabled = !isSpeakingPreview,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("test_ai_voice_button")
                                ) {
                                    Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSpeakingPreview) "Berbicara..." else "Uji Suara AI")
                                }

                                Button(
                                    onClick = {
                                        onUpdateSettings(
                                            unknownCallMode != UnknownCallMode.ALLOW,
                                            silentNoNotif,
                                            dndProtectWhatsApp,
                                            realtimeAlerts,
                                            unknownCallMode,
                                            aiScriptDraft,
                                            blockUnknownWhatsApp
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("save_ai_voice_script_button")
                                ) {
                                    Text("Simpan Teks")
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = CyanSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Buat Variasi Kalimat dengan Gemini AI:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanSecondary
                                )
                            }

                            if (isGeneratingAiScript) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Gemini AI sedang menyusun kalimat...", style = MaterialTheme.typography.bodyMedium)
                                }
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AiVoiceTone.entries.forEach { tone ->
                                        FilledTonalButton(
                                            onClick = {
                                                onGenerateAiScript(
                                                    tone,
                                                    unknownCallMode != UnknownCallMode.ALLOW,
                                                    silentNoNotif,
                                                    dndProtectWhatsApp,
                                                    realtimeAlerts,
                                                    unknownCallMode,
                                                    blockUnknownWhatsApp
                                                )
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("generate_ai_tone_${tone.name.lowercase()}")
                                        ) {
                                            Text(tone.label, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                unknownCallMode == UnknownCallMode.AI_VOICE_ANSWER &&
                                !hasAnswerCallsPerm
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        permissionsLauncher.launch(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.PhoneCallback, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Izinkan Jawab Telepon Otomatis")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Perlindungan Panggilan WhatsApp Atas Izin Pemilik Perangkat
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pemblokiran Panggilan WhatsApp (Izin Pemilik)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Atas izin pemilik perangkat, GateShield dapat menolak panggilan masuk WhatsApp dari nomor yang tidak disave di kontak. Kontak tersimpan tetap masuk normal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    PermissionSetupRow(
                        icon = Icons.Filled.Call,
                        title = "Izin Akses Notifikasi Panggilan WhatsApp",
                        subtitle = if (hasWhatsAppNotifAccess) {
                            "Diizinkan pemilik perangkat"
                        } else {
                            "Diperlukan agar aplikasi dapat mendeteksi & menolak WA asing"
                        },
                        granted = hasWhatsAppNotifAccess,
                        buttonLabel = if (hasWhatsAppNotifAccess) "Aktif" else "Beri Izin",
                        testTag = "grant_whatsapp_listener_button",
                        onClick = { WhatsAppCallGuardService.openNotificationListenerSettings(context) }
                    )

                    SettingToggleRow(
                        icon = Icons.Filled.PhoneLocked,
                        title = "Blokir Panggilan WhatsApp Tidak Dikenal",
                        subtitle = "Jika aktif & diizinkan, panggilan WhatsApp dari nomor asing ditolak otomatis.",
                        checked = blockUnknownWhatsApp,
                        testTag = "switch_block_unknown_whatsapp",
                        onCheckedChange = { newVal ->
                            if (newVal && !hasWhatsAppNotifAccess) {
                                WhatsAppCallGuardService.openNotificationListenerSettings(context)
                            }
                            onUpdateSettings(
                                autoBlock,
                                silentNoNotif,
                                dndProtectWhatsApp,
                                realtimeAlerts,
                                unknownCallMode,
                                aiScriptDraft,
                                newVal
                            )
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Integrasi Perangkat & Izin Sistem",
                        style = MaterialTheme.typography.titleLarge
                    )

                    PermissionSetupRow(
                        icon = Icons.Filled.Shield,
                        title = "Penyaring Panggilan Sistem (Call Screening)",
                        subtitle = if (hasCallScreeningRole) "Aktif — menyaring telepon seluler sebelum berdering" else "Wajib diaktifkan untuk memblokir spam tanpa notifikasi",
                        granted = hasCallScreeningRole,
                        buttonLabel = if (hasCallScreeningRole) "Aktif" else "Aktifkan",
                        testTag = "enable_call_screening_button",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val roleManager = context.getSystemService(RoleManager::class.java)
                                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                                    roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                                }
                            }
                        }
                    )

                    PermissionSetupRow(
                        icon = Icons.Filled.Contacts,
                        title = "Akses Kontak & Telepon Perangkat",
                        subtitle = if (hasContactsPerm && hasAnswerCallsPerm) "Tersambung — nomor tersimpan selalu aman" else "Diperlukan agar kontak tersimpan lolos & AI dapat menjawab",
                        granted = hasContactsPerm && hasPhoneStatePerm && hasAnswerCallsPerm,
                        buttonLabel = if (hasContactsPerm && hasPhoneStatePerm && hasAnswerCallsPerm) "Diizinkan" else "Izinkan",
                        testTag = "grant_contacts_permission_button",
                        onClick = {
                            val perms = buildList {
                                add(Manifest.permission.READ_CONTACTS)
                                add(Manifest.permission.READ_PHONE_STATE)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    add(Manifest.permission.ANSWER_PHONE_CALLS)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            permissionsLauncher.launch(perms)
                        }
                    )

                    PermissionSetupRow(
                        icon = Icons.Filled.DoNotDisturbOn,
                        title = "Integrasi DND Pintar Perangkat",
                        subtitle = if (hasDndAccess) "Aktif — DND mengizinkan kontak tersimpan & pesan" else "Izinkan akses DND agar nomor asing senyap",
                        granted = hasDndAccess,
                        buttonLabel = if (hasDndAccess) "Atur" else "Beri Izin",
                        testTag = "grant_dnd_access_button",
                        onClick = { DndPolicyManager.openDndSettings(context) }
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionSetupRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Notifikasi Real-Time GateContact",
                            subtitle = if (hasNotifPerm) "Aktif untuk tag GateContact baru (blokir spam tetap senyap)" else "Izinkan notifikasi agar tahu saat nomor Anda disave orang",
                            granted = hasNotifPerm,
                            buttonLabel = if (hasNotifPerm) "Aktif" else "Izinkan",
                            testTag = "grant_notifications_button",
                            onClick = {
                                permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                            }
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Kontrol Notifikasi & DND",
                        style = MaterialTheme.typography.titleLarge
                    )

                    SettingToggleRow(
                        icon = Icons.Filled.NotificationsOff,
                        title = "Mode Senyap Tanpa Notifikasi",
                        subtitle = "Tidak ada dering, getar, maupun notifikasi panggilan tak terjawab untuk nomor yang diblokir.",
                        checked = silentNoNotif,
                        testTag = "switch_silent_mode",
                        onCheckedChange = { newVal ->
                            onUpdateSettings(
                                autoBlock,
                                newVal,
                                dndProtectWhatsApp,
                                realtimeAlerts,
                                unknownCallMode,
                                aiScriptDraft,
                                blockUnknownWhatsApp
                            )
                        }
                    )

                    SettingToggleRow(
                        icon = Icons.Filled.Call,
                        title = "DND Perangkat (Kontak & WA Chat Aman)",
                        subtitle = "Mengaktifkan DND prioritas yang tetap meloloskan kontak tersimpan.",
                        checked = dndProtectWhatsApp && DndPolicyManager.isPriorityDndActive(context),
                        testTag = "switch_dnd_whatsapp_safe",
                        onCheckedChange = { newVal ->
                            if (!hasDndAccess) {
                                DndPolicyManager.openDndSettings(context)
                            } else {
                                DndPolicyManager.applyWhatsAppSafeDnd(context, newVal)
                                onUpdateSettings(
                                    autoBlock,
                                    silentNoNotif,
                                    newVal,
                                    realtimeAlerts,
                                    unknownCallMode,
                                    aiScriptDraft,
                                    blockUnknownWhatsApp
                                )
                            }
                        }
                    )

                    SettingToggleRow(
                        icon = Icons.Filled.NotificationsActive,
                        title = "Notifikasi Real-Time Tag GateContact",
                        subtitle = "Peringatan instan saat ada yang menyimpan nomor Anda dengan nama baru.",
                        checked = realtimeAlerts,
                        testTag = "switch_realtime_tag_alerts",
                        onCheckedChange = { newVal ->
                            onUpdateSettings(
                                autoBlock,
                                silentNoNotif,
                                dndProtectWhatsApp,
                                newVal,
                                unknownCallMode,
                                aiScriptDraft,
                                blockUnknownWhatsApp
                            )
                        }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Daftar Putih Tambahan",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Nomor selain kontak perangkat yang selalu diizinkan masuk",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showWhitelistDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_whitelist_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah")
                }
            }
        }

        if (whitelistItems.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Semua nomor yang sudah Anda save di Kontak HP otomatis masuk daftar aman. Tambahkan nomor kurir atau darurat di sini jika tidak ingin disave ke kontak.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(whitelistItems, key = { it.phoneKey }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = entry.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = PhoneNumberUtils.formatReadablePhone(entry.phoneKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onRemoveWhitelist(entry.phoneKey) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Hapus dari daftar putih",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        item {
            ApkDownloadCard()
        }
    }

    if (showWhitelistDialog) {
        AddWhitelistDialog(
            onDismiss = { showWhitelistDialog = false },
            onConfirm = { phone, label ->
                onAddWhitelist(phone, label)
                showWhitelistDialog = false
            }
        )
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = EmeraldPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFCBD5E1)
        )
    }
}

@Composable
private fun PermissionSetupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (granted) EmeraldPrimary.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) EmeraldPrimary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Text(text = buttonLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        )
    }
}

@Composable
private fun AddWhitelistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Daftar Putih") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Nomor Telepon (mis. 0812...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whitelist_phone_input")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (mis. Kurir / Kantor)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whitelist_label_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(phone, label) },
                enabled = phone.filter { it.isDigit() }.length >= 4,
                modifier = Modifier.testTag("confirm_whitelist_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
