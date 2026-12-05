package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.local.LocalScreenedCallEntity
import com.example.service.DeviceContactItem
import com.example.util.PhoneNumberUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GateShieldRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch" }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = displayName.trim().ifEmpty { "Pengguna GateShield" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "autoBlockUnknown" to true,
                    "silentModeNoNotif" to true,
                    "dndProtectWhatsApp" to true,
                    "realtimeTagAlerts" to true,
                    "contactsOptInSynced" to false,
                    "syncedContactsCount" to 0,
                    "unknownCallMode" to "SILENT_BLOCK",
                    "aiAnswerScript" to "Mohon maaf, orangnya sudah tidak ada.",
                    "blockUnknownWhatsApp" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateProtectionSettings(
        userId: String,
        autoBlockUnknown: Boolean,
        silentModeNoNotif: Boolean,
        dndProtectWhatsApp: Boolean,
        realtimeTagAlerts: Boolean,
        unknownCallMode: String,
        aiAnswerScript: String,
        blockUnknownWhatsApp: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanScript = aiAnswerScript.trim()
                .ifEmpty { "Mohon maaf, orangnya sudah tidak ada." }
                .take(300)
            val safeMode = if (unknownCallMode in listOf("SILENT_BLOCK", "AI_VOICE_ANSWER", "ALLOW")) {
                unknownCallMode
            } else {
                "SILENT_BLOCK"
            }
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "autoBlockUnknown" to autoBlockUnknown,
                        "silentModeNoNotif" to silentModeNoNotif,
                        "dndProtectWhatsApp" to dndProtectWhatsApp,
                        "realtimeTagAlerts" to realtimeTagAlerts,
                        "unknownCallMode" to safeMode,
                        "aiAnswerScript" to cleanScript,
                        "blockUnknownWhatsApp" to blockUnknownWhatsApp,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimPhoneNumber(userId: String, rawPhone: String, displayName: String): Result<String> {
        val phoneKey = PhoneNumberUtils.normalizePhoneKey(rawPhone)
        if (!PhoneNumberUtils.isValidPhoneKey(phoneKey)) {
            return Result.failure(IllegalArgumentException("Nomor telepon tidak valid (minimal 4 digit)."))
        }
        val readable = PhoneNumberUtils.formatReadablePhone(phoneKey).take(30)
        val userPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)

            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "claimedPhoneKey" to phoneKey,
                        "claimedPhoneDisplay" to readable,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            val entryRef = db.collection("directory_entries").document(phoneKey)
            val existingEntry = entryRef.get().await()
            if (!existingEntry.exists()) {
                val safeTag = displayName.trim().ifEmpty { "Pemilik Nomor" }.take(60)
                entryRef.set(
                    mapOf(
                        "phoneKey" to phoneKey,
                        "maskedNumber" to PhoneNumberUtils.formatMaskedNumber(phoneKey),
                        "topTag" to safeTag,
                        "topCategory" to TagCategory.PERSONAL.name,
                        "recentTags" to listOf(safeTag),
                        "tagCount" to 1,
                        "spamReports" to 0,
                        "safeReports" to 1,
                        "lastContributorUid" to uid,
                        "claimedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingClaim = existingEntry.getString("claimedByUid")
                if (existingClaim.isNullOrBlank() || existingClaim == uid) {
                    entryRef.update(
                        mapOf(
                            "claimedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(phoneKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }

    fun observeBlockedCalls(userId: String): Flow<List<BlockedCallRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/blocked_calls"
        emitAll(
            db.collection("users").document(uid).collection("blocked_calls")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { it.toObjects(BlockedCallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun syncLocalCallsToCloud(userId: String, calls: List<LocalScreenedCallEntity>): Result<List<Long>> {
        if (calls.isEmpty()) return Result.success(emptyList())
        val basePath = "users/$userId/blocked_calls"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val syncedIds = mutableListOf<Long>()
            for (call in calls) {
                val docId = "call_${call.timestampMillis}_${call.localId}"
                val docRef = db.collection("users").document(uid).collection("blocked_calls").document(docId)
                val safeKey = call.phoneKey.ifBlank { "unknown" }.take(25)
                val safeDisplay = call.displayNumber.ifBlank { "Nomor Tersembunyi" }.take(30)
                val safeReason = call.reason.ifBlank { "Disaring GateShield" }.take(120)
                val safeAction = if (call.action in listOf(
                        "BLOCKED_SILENT",
                        "AI_ANSWERED_CELLULAR",
                        "BLOCKED_WHATSAPP_SILENT",
                        "ALLOWED_CONTACT",
                        "ALLOWED_WHITELIST",
                        "ALLOWED_WHATSAPP"
                    )
                ) {
                    call.action
                } else {
                    "BLOCKED_SILENT"
                }
                val safeSource = if (call.callSource == "VOIP_WHATSAPP") "VOIP_WHATSAPP" else "CELLULAR"

                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "phoneKey" to safeKey,
                        "displayNumber" to safeDisplay,
                        "action" to safeAction,
                        "reason" to safeReason,
                        "silentNoNotif" to call.silentNoNotif,
                        "callSource" to safeSource,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                syncedIds.add(call.localId)
            }
            Result.success(syncedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    fun observeWhitelist(userId: String): Flow<List<WhitelistEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/whitelist"
        emitAll(
            db.collection("users").document(uid).collection("whitelist")
                .snapshots()
                .map { it.toObjects(WhitelistEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addWhitelistNumber(userId: String, rawPhone: String, label: String): Result<String> {
        val phoneKey = PhoneNumberUtils.normalizePhoneKey(rawPhone)
        if (!PhoneNumberUtils.isValidPhoneKey(phoneKey)) {
            return Result.failure(IllegalArgumentException("Nomor telepon tidak valid."))
        }
        val cleanLabel = label.trim().ifEmpty { "Nomor Tepercaya" }.take(60)
        val path = "users/$userId/whitelist/$phoneKey"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("whitelist").document(phoneKey)
                .set(
                    mapOf(
                        "userId" to uid,
                        "phoneKey" to phoneKey,
                        "label" to cleanLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(phoneKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeWhitelistNumber(userId: String, phoneKey: String): Result<Unit> {
        val path = "users/$userId/whitelist/$phoneKey"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("whitelist").document(phoneKey)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeTagAlerts(userId: String): Flow<List<TagAlert>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/tag_alerts"
        emitAll(
            db.collection("users").document(uid).collection("tag_alerts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { it.toObjects(TagAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun recordRealtimeTagAlert(
        userId: String,
        targetPhoneKey: String,
        tagName: String,
        category: String
    ): Result<Unit> {
        val cleanKey = PhoneNumberUtils.normalizePhoneKey(targetPhoneKey)
        if (!PhoneNumberUtils.isValidPhoneKey(cleanKey)) return Result.success(Unit)
        val safeTag = tagName.trim().take(60).ifEmpty { "Tag Baru" }
        val safeCat = TagCategory.fromRaw(category).name
        val alertId = "alert_${cleanKey}_${PhoneNumberUtils.slugifyTagId(userId, safeTag).take(36)}"
        val path = "users/$userId/tag_alerts/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("tag_alerts").document(alertId)
            if (!ref.get().await().exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "targetPhoneKey" to cleanKey,
                        "tagName" to safeTag,
                        "category" to safeCat,
                        "readStatus" to "UNREAD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAlertRead(userId: String, alertId: String): Result<Unit> {
        val path = "users/$userId/tag_alerts/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("tag_alerts").document(alertId)
                .update(
                    mapOf(
                        "readStatus" to "READ",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeDirectoryEntry(phoneKey: String): Flow<DirectoryEntry?> = flow {
        val uid = requireUserId()
        require(PhoneNumberUtils.isValidPhoneKey(phoneKey)) { "Format nomor tidak valid." }
        val path = "directory_entries/$phoneKey"
        emitAll(
            db.collection("directory_entries").document(phoneKey)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeContactTags(phoneKey: String): Flow<List<ContactTag>> = flow {
        val uid = requireUserId()
        require(PhoneNumberUtils.isValidPhoneKey(phoneKey)) { "Format nomor tidak valid." }
        val path = "directory_entries/$phoneKey/tags"
        emitAll(
            db.collection("directory_entries").document(phoneKey).collection("tags")
                .whereEqualTo("targetPhoneKey", phoneKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ContactTag::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addCommunityTag(
        rawPhone: String,
        tagName: String,
        category: TagCategory,
        spamFlag: Boolean
    ): Result<String> {
        val phoneKey = PhoneNumberUtils.normalizePhoneKey(rawPhone)
        val cleanTag = tagName.trim().take(60)
        if (!PhoneNumberUtils.isValidPhoneKey(phoneKey)) {
            return Result.failure(IllegalArgumentException("Nomor telepon harus berisi 4–20 digit."))
        }
        if (cleanTag.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nama tag tidak boleh kosong."))
        }

        val entryPath = "directory_entries/$phoneKey"
        return try {
            val uid = requireUserId()
            val entryRef = db.collection("directory_entries").document(phoneKey)
            val tagId = PhoneNumberUtils.slugifyTagId(uid, cleanTag)
            val tagRef = entryRef.collection("tags").document(tagId)

            val existingTagSnap = tagRef.get().await()
            if (existingTagSnap.exists()) {
                tagRef.update(
                    mapOf(
                        "tagName" to cleanTag,
                        "category" to category.name,
                        "spamFlag" to spamFlag,
                        "sourcePlatform" to "ANDROID",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                tagRef.set(
                    mapOf(
                        "targetPhoneKey" to phoneKey,
                        "tagName" to cleanTag,
                        "category" to category.name,
                        "spamFlag" to spamFlag,
                        "sourcePlatform" to "ANDROID",
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingEntrySnap = entryRef.get().await()
            if (!existingEntrySnap.exists()) {
                entryRef.set(
                    mapOf(
                        "phoneKey" to phoneKey,
                        "maskedNumber" to PhoneNumberUtils.formatMaskedNumber(phoneKey),
                        "topTag" to cleanTag,
                        "topCategory" to category.name,
                        "recentTags" to listOf(cleanTag),
                        "tagCount" to 1,
                        "spamReports" to if (spamFlag) 1 else 0,
                        "safeReports" to if (spamFlag) 0 else 1,
                        "lastContributorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val prevTags = (existingEntrySnap.get("recentTags") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val updatedTags = (listOf(cleanTag) + prevTags.filter { !it.equals(cleanTag, ignoreCase = true) }).take(20)
                val prevCount = (existingEntrySnap.getLong("tagCount") ?: 0L).toInt().coerceAtMost(999999)
                val prevSpam = (existingEntrySnap.getLong("spamReports") ?: 0L).toInt().coerceAtMost(999999)
                val prevSafe = (existingEntrySnap.getLong("safeReports") ?: 0L).toInt().coerceAtMost(999999)

                entryRef.update(
                    mapOf(
                        "topTag" to cleanTag,
                        "topCategory" to category.name,
                        "recentTags" to updatedTags,
                        "tagCount" to (prevCount + 1),
                        "spamReports" to (prevSpam + if (spamFlag) 1 else 0),
                        "safeReports" to (prevSafe + if (spamFlag) 0 else 1),
                        "lastContributorUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(phoneKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, entryPath)
            Result.failure(e)
        }
    }

    suspend fun syncOptInContactsToDirectory(
        userId: String,
        contacts: List<DeviceContactItem>,
        onProgress: (Int, Int) -> Unit
    ): Result<Int> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val total = contacts.size
            var synced = 0
            for (contact in contacts) {
                val res = addCommunityTag(
                    rawPhone = contact.phoneKey,
                    tagName = contact.savedName,
                    category = TagCategory.PERSONAL,
                    spamFlag = false
                )
                if (res.isSuccess) {
                    synced++
                }
                onProgress(synced, total)
            }
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "contactsOptInSynced" to true,
                        "syncedContactsCount" to synced,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
