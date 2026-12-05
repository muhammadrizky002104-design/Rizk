package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.cloud.ContactTag
import com.example.data.cloud.TagCategory
import com.example.data.cloud.UserProfile
import com.example.service.DeviceContactItem
import com.example.service.DeviceContactsHelper
import com.example.ui.GateContactSearchResult
import com.example.ui.UiState
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldPrimary
import com.example.util.PhoneNumberUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GateContactTabScreen(
    userProfileState: UiState<UserProfile?>,
    myNumberSummaryState: UiState<GateContactSearchResult?>,
    searchPhoneKey: String,
    searchResultState: UiState<GateContactSearchResult?>,
    isSyncingContacts: Boolean,
    syncProgress: Pair<Int, Int>?,
    onClaimMyNumber: (String) -> Unit,
    onSearchPhone: (String) -> Unit,
    onAddTag: (rawPhone: String, tagName: String, category: TagCategory, spamFlag: Boolean) -> Unit,
    onSyncContactsOptIn: (List<DeviceContactItem>) -> Unit
) {
    val context = LocalContext.current
    val profile = (userProfileState as? UiState.Success)?.data
    var searchInput by remember(searchPhoneKey) {
        mutableStateOf(if (searchPhoneKey.isNotEmpty()) PhoneNumberUtils.formatReadablePhone(searchPhoneKey) else "")
    }
    var showClaimDialog by remember { mutableStateOf(false) }
    var showAddTagDialogForPhone by remember { mutableStateOf<String?>(null) }
    var showSyncConsentDialog by remember { mutableStateOf(false) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showSyncConsentDialog = true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        CyanSecondary.copy(alpha = 0.35f),
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_gatecontact_banner_1796438131936),
                    contentDescription = "Banner Jaringan GateContact Cloud",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x440B111E), Color(0xE60B111E))
                            )
                        )
                        .padding(16.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlatformBadge(icon = Icons.Filled.PhoneAndroid, text = "Android")
                            PlatformBadge(icon = Icons.Filled.PhoneIphone, text = "iOS Sync")
                            PlatformBadge(icon = Icons.Filled.Public, text = "Cloud Real-Time")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "GateContact • Cek Nama & Tag",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Ketahui bagaimana nomor Anda atau orang lain disimpan di seluruh perangkat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        // My Claimed Number Card ("Kita disave apa oleh orang lain?")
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nomor Saya (Saya Disave Apa?)",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = profile?.claimedPhoneDisplay ?: "Belum ditautkan",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (profile?.claimedPhoneKey != null) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showClaimDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("claim_my_number_button")
                        ) {
                            Text(if (profile?.claimedPhoneKey == null) "Tautkan" else "Ubah")
                        }
                    }

                    when (myNumberSummaryState) {
                        is UiState.Loading -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        is UiState.Error -> {
                            Text(
                                text = myNumberSummaryState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        is UiState.Success -> {
                            val myData = myNumberSummaryState.data
                            if (myData == null) {
                                Text(
                                    text = "Tautkan nomor HP Anda untuk memantau secara real-time nama atau tag apa yang digunakan orang lain saat menyimpan nomor Anda.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val tags = myData.tags
                                val recent = myData.entry?.recentTags.orEmpty()
                                val combinedTagLabels = (tags.map { it.tagName } + recent).distinct()

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = EmeraldPrimary.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "${combinedTagLabels.size} Tag Ditemukan",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = EmeraldPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    if ((myData.entry?.spamReports ?: 0L) > 0L) {
                                        Surface(
                                            color = CoralDanger.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "${myData.entry?.spamReports} Laporan Spam",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CoralDanger,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                if (combinedTagLabels.isEmpty()) {
                                    Text(
                                        text = "Belum ada tag tersimpan dari pengguna lain. Setiap tag baru dari Android/iOS akan memicu notifikasi real-time.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        combinedTagLabels.forEach { tagLabel ->
                                            AssistChip(
                                                onClick = {},
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Badge,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(tagLabel) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Opt-in Contact Sync Button
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                showSyncConsentDialog = true
                            } else {
                                contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        enabled = !isSyncingContacts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("sync_contacts_gatecontact_button")
                    ) {
                        if (isSyncingContacts) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            val p = syncProgress
                            Text(
                                text = if (p != null) "Menyinkronkan ${p.first}/${p.second} kontak..." else "Menyinkronkan..."
                            )
                        } else {
                            Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (profile?.contactsOptInSynced == true) {
                                    "Perbarui Sinkronisasi Kontak (${profile.syncedContactsCount} tersinkron)"
                                } else {
                                    "Sinkronkan Kontak Perangkat ke Cloud (Opsional)"
                                }
                            )
                        }
                    }
                }
            }
        }

        // Phone Number Lookup Section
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
                        text = "Cari & Cek Nomor Telepon",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            label = { Text("Nomor HP (mis. 08123456789)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gatecontact_search_input")
                        )
                        Button(
                            onClick = { onSearchPhone(searchInput) },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("gatecontact_search_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = "Cari nomor")
                        }
                    }
                }
            }
        }

        when (searchResultState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = searchResultState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                val result = searchResultState.data
                if (result != null) {
                    item {
                        SearchResultSummaryCard(
                            result = result,
                            onAddTagClick = { showAddTagDialogForPhone = result.phoneKey }
                        )
                    }

                    if (result.tags.isNotEmpty()) {
                        items(result.tags, key = { it.id }) { tag ->
                            ContactTagRowCard(tag = tag)
                        }
                    }
                }
            }
        }
    }

    if (showClaimDialog) {
        ClaimNumberDialog(
            initialPhone = profile?.claimedPhoneDisplay.orEmpty(),
            onDismiss = { showClaimDialog = false },
            onConfirm = { raw ->
                onClaimMyNumber(raw)
                showClaimDialog = false
            }
        )
    }

    showAddTagDialogForPhone?.let { targetPhone ->
        AddCommunityTagDialog(
            phoneDisplay = PhoneNumberUtils.formatReadablePhone(targetPhone),
            onDismiss = { showAddTagDialogForPhone = null },
            onConfirm = { tagName, category, spamFlag ->
                onAddTag(targetPhone, tagName, category, spamFlag)
                showAddTagDialogForPhone = null
            }
        )
    }

    if (showSyncConsentDialog) {
        AlertDialog(
            onDismissRequest = { showSyncConsentDialog = false },
            title = { Text("Sinkronisasi Direktori GateContact") },
            text = {
                Text(
                    "Dengan persetujuan Anda, GateShield akan membaca daftar nama kontak yang tersimpan di HP Anda dan menyinkronkan labelnya ke direktori cloud Firebase agar pengguna Android & iOS dapat melihat tag GateContact secara real-time."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSyncConsentDialog = false
                        val contacts = DeviceContactsHelper.readAllDeviceContacts(context)
                        onSyncContactsOptIn(contacts)
                    },
                    modifier = Modifier.testTag("confirm_sync_contacts_button")
                ) {
                    Text("Setuju & Sinkronkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSyncConsentDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun PlatformBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Surface(
        color = Color(0xFF1E293B).copy(alpha = 0.85f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = CyanSecondary, modifier = Modifier.size(13.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun SearchResultSummaryCard(
    result: GateContactSearchResult,
    onAddTagClick: () -> Unit
) {
    val entry = result.entry
    val spamCount = entry?.spamReports ?: 0L
    val safeCount = entry?.safeReports ?: 0L
    val isHighRisk = spamCount > safeCount && spamCount > 0L

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                (if (isHighRisk) CoralDanger else EmeraldPrimary).copy(alpha = 0.4f),
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.formattedNumber,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = entry?.topTag ?: "Belum ada tag di direktori cloud",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (isHighRisk) CoralDanger else EmeraldPrimary
                    )
                }
                Icon(
                    imageVector = if (isHighRisk) Icons.Filled.Warning else Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = if (isHighRisk) CoralDanger else EmeraldPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }

            if (entry != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Total Tag: ${entry.tagCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Aman: $safeCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Spam: $spamCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralDanger
                    )
                }
            }

            Button(
                onClick = onAddTagClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("add_community_tag_button")
            ) {
                Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tambah Tag / Laporkan Nomor Ini")
            }
        }
    }
}

@Composable
private fun ContactTagRowCard(tag: ContactTag) {
    val category = TagCategory.fromRaw(tag.category)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag.tagName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${category.labelId} • Sumber: ${tag.sourcePlatform}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (tag.spamFlag) {
                Surface(
                    color = CoralDanger.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "SPAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralDanger,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ClaimNumberDialog(
    initialPhone: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var phone by remember { mutableStateOf(initialPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tautkan Nomor HP Anda") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan nomor Anda agar GateShield dapat memantau secara real-time nama apa yang disimpan orang lain untuk nomor ini.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Nomor Anda (mis. 0812...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("claim_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(phone) },
                enabled = phone.filter { it.isDigit() }.length >= 4,
                modifier = Modifier.testTag("confirm_claim_phone_button")
            ) {
                Text("Tautkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCommunityTagDialog(
    phoneDisplay: String,
    onDismiss: () -> Unit,
    onConfirm: (tagName: String, category: TagCategory, spamFlag: Boolean) -> Unit
) {
    var tagName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(TagCategory.PERSONAL) }
    var spamFlag by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Beri Tag untuk $phoneDisplay") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tagName,
                    onValueChange = { tagName = it },
                    label = { Text("Nama / Label Tag (mis. Budi Kantor)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("community_tag_name_input")
                )
                Text("Kategori", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TagCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                if (cat == TagCategory.SPAM || cat == TagCategory.SCAM) {
                                    spamFlag = true
                                }
                            },
                            label = { Text(cat.labelId) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tandai sebagai Spam / Penipuan", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = spamFlag,
                        onCheckedChange = { spamFlag = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tagName, selectedCategory, spamFlag) },
                enabled = tagName.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_community_tag_button")
            ) {
                Text("Simpan Tag")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
