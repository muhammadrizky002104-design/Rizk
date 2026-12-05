package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiVoiceAssistant
import com.example.data.ai.AiVoiceTone
import com.example.data.cloud.BlockedCallRecord
import com.example.data.cloud.ContactTag
import com.example.data.cloud.DirectoryEntry
import com.example.data.cloud.GateShieldRepository
import com.example.data.cloud.TagAlert
import com.example.data.cloud.TagCategory
import com.example.data.cloud.UserProfile
import com.example.data.cloud.WhitelistEntry
import com.example.data.local.LocalScreenedCallDao
import com.example.data.local.LocalScreenedCallEntity
import com.example.data.local.ShieldPreferences
import com.example.data.local.UnknownCallMode
import com.example.service.AiCallResponderManager
import com.example.service.DeviceContactItem
import com.example.util.PhoneNumberUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RealtimeNotificationEvent(
    val id: Int,
    val phoneDisplay: String,
    val tagName: String,
    val category: String
)

data class GateContactSearchResult(
    val phoneKey: String,
    val formattedNumber: String,
    val entry: DirectoryEntry?,
    val tags: List<ContactTag>
)

@OptIn(ExperimentalCoroutinesApi::class)
class GateShieldViewModel(
    private val repository: GateShieldRepository,
    private val localDao: LocalScreenedCallDao,
    private val prefs: ShieldPreferences,
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    private val aiVoiceAssistant: AiVoiceAssistant = AiVoiceAssistant()
) : ViewModel() {

    private val _searchPhoneKey = MutableStateFlow("")
    val searchPhoneKey: StateFlow<String> = _searchPhoneKey.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSyncingContacts = MutableStateFlow(false)
    val isSyncingContacts: StateFlow<Boolean> = _isSyncingContacts.asStateFlow()

    private val _syncProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val syncProgress: StateFlow<Pair<Int, Int>?> = _syncProgress.asStateFlow()

    private val _isGeneratingAiScript = MutableStateFlow(false)
    val isGeneratingAiScript: StateFlow<Boolean> = _isGeneratingAiScript.asStateFlow()

    private val _realtimeNotificationEvents = MutableSharedFlow<RealtimeNotificationEvent>(extraBufferCapacity = 8)
    val realtimeNotificationEvents: SharedFlow<RealtimeNotificationEvent> = _realtimeNotificationEvents.asSharedFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { profile ->
                if (profile != null) {
                    prefs.autoBlockUnknown = profile.autoBlockUnknown
                    prefs.silentModeNoNotif = profile.silentModeNoNotif
                    prefs.dndProtectWhatsApp = profile.dndProtectWhatsApp
                    prefs.realtimeTagAlerts = profile.realtimeTagAlerts
                    prefs.unknownCallMode = UnknownCallMode.fromRaw(profile.unknownCallMode)
                    prefs.aiAnswerScript = profile.aiAnswerScript.ifBlank { AiCallResponderManager.DEFAULT_AI_SCRIPT }
                    prefs.blockUnknownWhatsApp = profile.blockUnknownWhatsApp
                }
                UiState.Success(profile)
            }
            .catch { error -> emit(handleStreamError(error, "Gagal memuat profil")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val localCalls: StateFlow<List<LocalScreenedCallEntity>> =
        localDao.observeRecentCalls()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cloudCallsState: StateFlow<UiState<List<BlockedCallRecord>>> =
        repository.observeBlockedCalls(currentUserId)
            .map<List<BlockedCallRecord>, UiState<List<BlockedCallRecord>>> { UiState.Success(it) }
            .catch { error -> emit(handleStreamError(error, "Gagal memuat riwayat panggilan")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val whitelistState: StateFlow<UiState<List<WhitelistEntry>>> =
        repository.observeWhitelist(currentUserId)
            .map<List<WhitelistEntry>, UiState<List<WhitelistEntry>>> { list ->
                prefs.whitelistedKeys = list.map { it.phoneKey }.toSet()
                UiState.Success(list)
            }
            .catch { error -> emit(handleStreamError(error, "Gagal memuat daftar putih")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val tagAlertsState: StateFlow<UiState<List<TagAlert>>> =
        repository.observeTagAlerts(currentUserId)
            .map<List<TagAlert>, UiState<List<TagAlert>>> { UiState.Success(it) }
            .catch { error -> emit(handleStreamError(error, "Gagal memuat notifikasi real-time")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myNumberSummaryState: StateFlow<UiState<GateContactSearchResult?>> =
        userProfileState
            .flatMapLatest { state ->
                val claimedKey = (state as? UiState.Success)?.data?.claimedPhoneKey.orEmpty()
                if (!PhoneNumberUtils.isValidPhoneKey(claimedKey)) {
                    flowOf<UiState<GateContactSearchResult?>>(UiState.Success(null))
                } else {
                    combine(
                        repository.observeDirectoryEntry(claimedKey),
                        repository.observeContactTags(claimedKey)
                    ) { entry, tags ->
                        checkAndTriggerRealtimeTagAlerts(claimedKey, tags)
                        UiState.Success(
                            GateContactSearchResult(
                                phoneKey = claimedKey,
                                formattedNumber = PhoneNumberUtils.formatReadablePhone(claimedKey),
                                entry = entry,
                                tags = tags
                            )
                        ) as UiState<GateContactSearchResult?>
                    }.catch { error ->
                        emit(handleStreamError(error, "Gagal memantau tag nomor Anda"))
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val searchResultState: StateFlow<UiState<GateContactSearchResult?>> =
        _searchPhoneKey
            .flatMapLatest { key ->
                if (!PhoneNumberUtils.isValidPhoneKey(key)) {
                    flowOf<UiState<GateContactSearchResult?>>(UiState.Success(null))
                } else {
                    combine(
                        repository.observeDirectoryEntry(key),
                        repository.observeContactTags(key)
                    ) { entry, tags ->
                        UiState.Success(
                            GateContactSearchResult(
                                phoneKey = key,
                                formattedNumber = PhoneNumberUtils.formatReadablePhone(key),
                                entry = entry,
                                tags = tags
                            )
                        ) as UiState<GateContactSearchResult?>
                    }.catch { error ->
                        emit(handleStreamError(error, "Gagal mencari nomor di GateContact"))
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(null))

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, currentUserDisplayName)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Gagal inisialisasi profil" }
            syncUnsyncedLocalCalls()
        }
    }

    fun syncUnsyncedLocalCalls() {
        viewModelScope.launch {
            val unsynced = localDao.getUnsyncedCalls()
            if (unsynced.isNotEmpty()) {
                repository.syncLocalCallsToCloud(currentUserId, unsynced)
                    .onSuccess { syncedIds ->
                        if (syncedIds.isNotEmpty()) {
                            localDao.markSynced(syncedIds)
                        }
                    }
            }
        }
    }

    fun updateProtectionSettings(
        autoBlockUnknown: Boolean,
        silentModeNoNotif: Boolean,
        dndProtectWhatsApp: Boolean,
        realtimeTagAlerts: Boolean,
        unknownCallMode: UnknownCallMode,
        aiAnswerScript: String,
        blockUnknownWhatsApp: Boolean
    ) {
        val cleanScript = aiAnswerScript.trim().ifEmpty { AiCallResponderManager.DEFAULT_AI_SCRIPT }
        prefs.autoBlockUnknown = autoBlockUnknown
        prefs.silentModeNoNotif = silentModeNoNotif
        prefs.dndProtectWhatsApp = dndProtectWhatsApp
        prefs.realtimeTagAlerts = realtimeTagAlerts
        prefs.unknownCallMode = unknownCallMode
        prefs.aiAnswerScript = cleanScript
        prefs.blockUnknownWhatsApp = blockUnknownWhatsApp

        viewModelScope.launch {
            repository.updateProtectionSettings(
                userId = currentUserId,
                autoBlockUnknown = autoBlockUnknown,
                silentModeNoNotif = silentModeNoNotif,
                dndProtectWhatsApp = dndProtectWhatsApp,
                realtimeTagAlerts = realtimeTagAlerts,
                unknownCallMode = unknownCallMode.name,
                aiAnswerScript = cleanScript,
                blockUnknownWhatsApp = blockUnknownWhatsApp
            ).onFailure {
                _actionMessage.value = it.localizedMessage ?: "Gagal menyimpan pengaturan"
            }
        }
    }

    fun generateAiVoiceScript(
        tone: AiVoiceTone,
        autoBlockUnknown: Boolean,
        silentModeNoNotif: Boolean,
        dndProtectWhatsApp: Boolean,
        realtimeTagAlerts: Boolean,
        unknownCallMode: UnknownCallMode,
        blockUnknownWhatsApp: Boolean
    ) {
        if (_isGeneratingAiScript.value) return
        _isGeneratingAiScript.value = true
        viewModelScope.launch {
            aiVoiceAssistant.generateVoiceScript(tone)
                .onSuccess { generatedScript ->
                    updateProtectionSettings(
                        autoBlockUnknown = autoBlockUnknown,
                        silentModeNoNotif = silentModeNoNotif,
                        dndProtectWhatsApp = dndProtectWhatsApp,
                        realtimeTagAlerts = realtimeTagAlerts,
                        unknownCallMode = unknownCallMode,
                        aiAnswerScript = generatedScript,
                        blockUnknownWhatsApp = blockUnknownWhatsApp
                    )
                    _actionMessage.value = "Kalimat suara AI diperbarui."
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "Gagal membuat variasi kalimat AI."
                }
            _isGeneratingAiScript.value = false
        }
    }

    fun claimPhoneNumber(rawPhone: String) {
        viewModelScope.launch {
            repository.claimPhoneNumber(currentUserId, rawPhone, currentUserDisplayName)
                .onSuccess {
                    _actionMessage.value = "Nomor berhasil ditautkan ke pemantauan real-time GateContact."
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Gagal menautkan nomor."
                }
        }
    }

    fun lookupPhoneNumber(rawInput: String) {
        val key = PhoneNumberUtils.normalizePhoneKey(rawInput)
        if (!PhoneNumberUtils.isValidPhoneKey(key)) {
            _actionMessage.value = "Masukkan minimal 4 digit nomor telepon yang valid."
            return
        }
        _searchPhoneKey.value = key
    }

    fun clearSearch() {
        _searchPhoneKey.value = ""
    }

    fun addCommunityTag(
        rawPhone: String,
        tagName: String,
        category: TagCategory,
        spamFlag: Boolean
    ) {
        viewModelScope.launch {
            repository.addCommunityTag(rawPhone, tagName, category, spamFlag)
                .onSuccess { key ->
                    _searchPhoneKey.value = key
                    _actionMessage.value = "Tag \"$tagName\" berhasil disinkronkan ke GateContact Cloud."
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Gagal menyimpan tag."
                }
        }
    }

    fun addWhitelistNumber(rawPhone: String, label: String) {
        viewModelScope.launch {
            repository.addWhitelistNumber(currentUserId, rawPhone, label)
                .onSuccess {
                    _actionMessage.value = "Nomor ditambahkan ke daftar putih (tidak akan diblokir)."
                }
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Gagal menambahkan daftar putih."
                }
        }
    }

    fun removeWhitelistNumber(phoneKey: String) {
        viewModelScope.launch {
            repository.removeWhitelistNumber(currentUserId, phoneKey)
                .onFailure {
                    _actionMessage.value = it.localizedMessage ?: "Gagal menghapus daftar putih."
                }
        }
    }

    fun markAlertRead(alertId: String) {
        viewModelScope.launch {
            repository.markAlertRead(currentUserId, alertId)
        }
    }

    fun syncDeviceContactsToGateContact(contacts: List<DeviceContactItem>) {
        if (contacts.isEmpty()) {
            _actionMessage.value = "Tidak ada kontak perangkat yang terbaca untuk disinkronkan."
            return
        }
        if (_isSyncingContacts.value) return
        _isSyncingContacts.value = true
        _syncProgress.value = 0 to contacts.size

        viewModelScope.launch {
            repository.syncOptInContactsToDirectory(currentUserId, contacts) { done, total ->
                _syncProgress.value = done to total
            }.onSuccess { count ->
                _actionMessage.value = "$count kontak berhasil disinkronkan ke direktori cloud GateContact."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Gagal menyinkronkan kontak."
            }
            _isSyncingContacts.value = false
            _syncProgress.value = null
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private fun checkAndTriggerRealtimeTagAlerts(claimedKey: String, tags: List<ContactTag>) {
        if (!prefs.realtimeTagAlerts || tags.isEmpty()) return
        val seen = prefs.knownAlertTagKeys.toMutableSet()
        val newlyDetected = tags.filter { tag ->
            val uniqueKey = "${claimedKey}_${tag.id}"
            !seen.contains(uniqueKey) && tag.authorUid != currentUserId
        }
        if (newlyDetected.isEmpty()) {
            // Seed existing own tags so they don't trigger self-alerts
            val allKeys = tags.map { "${claimedKey}_${it.id}" }
            if (!seen.containsAll(allKeys)) {
                seen.addAll(allKeys)
                prefs.knownAlertTagKeys = seen
            }
            return
        }

        newlyDetected.forEach { tag ->
            val uniqueKey = "${claimedKey}_${tag.id}"
            seen.add(uniqueKey)
            val phoneDisplay = PhoneNumberUtils.formatReadablePhone(claimedKey)
            _realtimeNotificationEvents.tryEmit(
                RealtimeNotificationEvent(
                    id = uniqueKey.hashCode(),
                    phoneDisplay = phoneDisplay,
                    tagName = tag.tagName,
                    category = tag.category
                )
            )
            viewModelScope.launch {
                repository.recordRealtimeTagAlert(
                    userId = currentUserId,
                    targetPhoneKey = claimedKey,
                    tagName = tag.tagName,
                    category = tag.category
                )
            }
        }
        prefs.knownAlertTagKeys = seen
    }

    private fun handleStreamError(error: Throwable, fallbackMessage: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, fallbackMessage, root)
        return UiState.Error(root.localizedMessage ?: fallbackMessage)
    }

    private companion object {
        const val TAG = "GateShieldVM"
    }
}
