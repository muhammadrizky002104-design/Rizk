package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.BlockedCallRecord
import com.example.data.cloud.TagAlert
import com.example.data.cloud.TagCategory
import com.example.data.local.LocalScreenedCallEntity
import com.example.ui.UiState
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldPrimary
import com.example.util.PhoneNumberUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    BLOCKED("Diblokir Senyap"),
    AI_ANSWERED("Dijawab AI"),
    WHATSAPP("WhatsApp"),
    ALLOWED("Kontak Aman")
}

private data class UnifiedCallItem(
    val id: String,
    val phoneKey: String,
    val displayNumber: String,
    val action: String,
    val reason: String,
    val silentNoNotif: Boolean,
    val timeMillis: Long
)

@Composable
fun HistoryTabScreen(
    localCalls: List<LocalScreenedCallEntity>,
    cloudCallsState: UiState<List<BlockedCallRecord>>,
    onLookupInGateContact: (phoneKey: String) -> Unit,
    onAddWhitelist: (phoneKey: String, label: String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }

    val cloudCalls = (cloudCallsState as? UiState.Success)?.data.orEmpty()
    val merged = remember(localCalls, cloudCalls) {
        val localItems = localCalls.map {
            UnifiedCallItem(
                id = "local_${it.localId}",
                phoneKey = it.phoneKey,
                displayNumber = it.displayNumber,
                action = it.action,
                reason = it.reason,
                silentNoNotif = it.silentNoNotif,
                timeMillis = it.timestampMillis
            )
        }
        val cloudItems = cloudCalls.map {
            UnifiedCallItem(
                id = "cloud_${it.id}",
                phoneKey = it.phoneKey,
                displayNumber = it.displayNumber,
                action = it.action,
                reason = it.reason,
                silentNoNotif = it.silentNoNotif,
                timeMillis = (it.createdAt?.seconds ?: 0L) * 1000L
            )
        }
        (localItems + cloudItems)
            .distinctBy { "${it.phoneKey}_${it.action}_${it.timeMillis / 60000L}" }
            .sortedByDescending { it.timeMillis }
    }

    val filtered = remember(merged, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> merged
            HistoryFilter.BLOCKED -> merged.filter { it.action == "BLOCKED_SILENT" || it.action == "BLOCKED_WHATSAPP_SILENT" }
            HistoryFilter.AI_ANSWERED -> merged.filter { it.action == "AI_ANSWERED_CELLULAR" }
            HistoryFilter.WHATSAPP -> merged.filter { it.action == "BLOCKED_WHATSAPP_SILENT" || it.action == "ALLOWED_WHATSAPP" }
            HistoryFilter.ALLOWED -> merged.filter { it.action == "ALLOWED_CONTACT" || it.action == "ALLOWED_WHITELIST" }
        }
    }

    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Riwayat Penyaringan Panggilan",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Panggilan tak dikenal diblokir senyap, dijawab suara AI (telepon biasa), atau disaring di WhatsApp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HistoryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Belum Ada Aktivitas Penyaringan",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Saat ada panggilan seluler atau WhatsApp masuk, GateShield akan otomatis memeriksa kontak perangkat dan mencatat hasilnya di sini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val isBlocked = item.action == "BLOCKED_SILENT" || item.action == "BLOCKED_WHATSAPP_SILENT"
                val isAiAnswered = item.action == "AI_ANSWERED_CELLULAR"
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isBlocked -> Icons.Filled.Block
                                        isAiAnswered -> Icons.Filled.NotificationsActive
                                        else -> Icons.Filled.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        isBlocked -> CoralDanger
                                        isAiAnswered -> CyanSecondary
                                        else -> EmeraldPrimary
                                    }
                                )
                                Column {
                                    Text(
                                        text = item.displayNumber,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = item.reason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (item.timeMillis > 0L) {
                                Text(
                                    text = timeFormat.format(Date(item.timeMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (PhoneNumberUtils.isValidPhoneKey(item.phoneKey)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { onLookupInGateContact(item.phoneKey) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cek di GateContact")
                                }
                                if (isBlocked) {
                                    TextButton(
                                        onClick = { onAddWhitelist(item.phoneKey, item.displayNumber) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Loloskan Nomor")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlertsAndAccountTabScreen(
    userEmail: String?,
    userDisplayName: String?,
    tagAlertsState: UiState<List<TagAlert>>,
    onMarkAlertRead: (String) -> Unit,
    onLookupPhone: (String) -> Unit,
    onSignOutClick: () -> Unit
) {
    val alerts = (tagAlertsState as? UiState.Success)?.data.orEmpty()
    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName?.ifBlank { "Pengguna GateShield" } ?: "Pengguna GateShield",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = userEmail ?: "Tersambung dengan Google",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOutClick,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralDanger),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Keluar")
                    }
                }
            }
        }

        item {
            Column {
                Text(
                    text = "Notifikasi Real-Time GateContact",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Peringatan otomatis ketika ada perangkat Android/iOS menyimpan nomor Anda dengan nama baru.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (alerts.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = CyanSecondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Belum Ada Notifikasi Tag Baru",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Pastikan nomor Anda sudah ditautkan di tab GateContact agar notifikasi real-time aktif.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(alerts, key = { it.id }) { alert ->
                val isUnread = alert.readStatus == "UNREAD"
                val category = TagCategory.fromRaw(alert.category)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUnread) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (isUnread) EmeraldPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (isUnread) "BARU • ${category.labelId}" else category.labelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUnread) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            alert.createdAt?.let { ts ->
                                Text(
                                    text = timeFormat.format(ts.toDate()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = "Nomor Anda disimpan sebagai \"${alert.tagName}\"",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Nomor: ${PhoneNumberUtils.formatReadablePhone(alert.targetPhoneKey)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onLookupPhone(alert.targetPhoneKey) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Lihat Detail")
                            }
                            if (isUnread) {
                                TextButton(
                                    onClick = { onMarkAlertRead(alert.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tandai Dibaca")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
