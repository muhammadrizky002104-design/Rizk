package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TagCategory(val labelId: String) {
    PERSONAL("Pribadi"),
    BUSINESS("Bisnis"),
    DELIVERY("Kurir / Paket"),
    SPAM("Spam / Telemarketer"),
    SCAM("Penipuan");

    companion object {
        fun fromRaw(raw: String?): TagCategory {
            return entries.firstOrNull { it.name == raw } ?: PERSONAL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val claimedPhoneKey: String? = null,
    val claimedPhoneDisplay: String? = null,
    val autoBlockUnknown: Boolean = true,
    val silentModeNoNotif: Boolean = true,
    val dndProtectWhatsApp: Boolean = true,
    val realtimeTagAlerts: Boolean = true,
    val contactsOptInSynced: Boolean = false,
    val syncedContactsCount: Long = 0L,
    val unknownCallMode: String = "SILENT_BLOCK",
    val aiAnswerScript: String = "Mohon maaf, orangnya sudah tidak ada.",
    val blockUnknownWhatsApp: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedCallRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneKey: String = "",
    val displayNumber: String = "",
    val action: String = "BLOCKED_SILENT",
    val reason: String = "",
    val silentNoNotif: Boolean = true,
    val callSource: String = "CELLULAR",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WhitelistEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneKey: String = "",
    val label: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TagAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetPhoneKey: String = "",
    val tagName: String = "",
    val category: String = "PERSONAL",
    val readStatus: String = "UNREAD",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val phoneKey: String = "",
    val maskedNumber: String = "",
    val topTag: String = "",
    val topCategory: String = "PERSONAL",
    val recentTags: List<String> = emptyList(),
    val tagCount: Long = 0L,
    val spamReports: Long = 0L,
    val safeReports: Long = 0L,
    val lastContributorUid: String = "",
    val claimedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactTag(
    @DocumentId val id: String = "",
    val targetPhoneKey: String = "",
    val tagName: String = "",
    val category: String = "PERSONAL",
    val spamFlag: Boolean = false,
    val sourcePlatform: String = "ANDROID",
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
