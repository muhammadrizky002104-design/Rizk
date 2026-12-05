package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.service.AiCallResponderManager

enum class UnknownCallMode(val label: String) {
    SILENT_BLOCK("Blokir Senyap"),
    AI_VOICE_ANSWER("Jawab Suara AI"),
    ALLOW("Izinkan");

    companion object {
        fun fromRaw(raw: String?): UnknownCallMode {
            return entries.firstOrNull { it.name == raw } ?: SILENT_BLOCK
        }
    }
}

class ShieldPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var autoBlockUnknown: Boolean
        get() = prefs.getBoolean(KEY_AUTO_BLOCK_UNKNOWN, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_BLOCK_UNKNOWN, value).apply()

    var silentModeNoNotif: Boolean
        get() = prefs.getBoolean(KEY_SILENT_NO_NOTIF, true)
        set(value) = prefs.edit().putBoolean(KEY_SILENT_NO_NOTIF, value).apply()

    var dndProtectWhatsApp: Boolean
        get() = prefs.getBoolean(KEY_DND_PROTECT_WHATSAPP, true)
        set(value) = prefs.edit().putBoolean(KEY_DND_PROTECT_WHATSAPP, value).apply()

    var realtimeTagAlerts: Boolean
        get() = prefs.getBoolean(KEY_REALTIME_TAG_ALERTS, true)
        set(value) = prefs.edit().putBoolean(KEY_REALTIME_TAG_ALERTS, value).apply()

    var unknownCallMode: UnknownCallMode
        get() = UnknownCallMode.fromRaw(prefs.getString(KEY_UNKNOWN_CALL_MODE, UnknownCallMode.SILENT_BLOCK.name))
        set(value) = prefs.edit().putString(KEY_UNKNOWN_CALL_MODE, value.name).apply()

    var aiAnswerScript: String
        get() = prefs.getString(KEY_AI_ANSWER_SCRIPT, AiCallResponderManager.DEFAULT_AI_SCRIPT)
            ?: AiCallResponderManager.DEFAULT_AI_SCRIPT
        set(value) = prefs.edit().putString(KEY_AI_ANSWER_SCRIPT, value).apply()

    var blockUnknownWhatsApp: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_UNKNOWN_WHATSAPP, false)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_UNKNOWN_WHATSAPP, value).apply()

    var whitelistedKeys: Set<String>
        get() = prefs.getStringSet(KEY_WHITELIST_SET, emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_WHITELIST_SET, value).apply()

    var knownAlertTagKeys: Set<String>
        get() = prefs.getStringSet(KEY_SEEN_TAG_IDS, emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_SEEN_TAG_IDS, value).apply()

    fun isWhitelisted(phoneKey: String): Boolean {
        if (phoneKey.isBlank()) return false
        return whitelistedKeys.contains(phoneKey)
    }

    companion object {
        private const val PREFS_NAME = "gateshield_prefs"
        private const val KEY_AUTO_BLOCK_UNKNOWN = "auto_block_unknown"
        private const val KEY_SILENT_NO_NOTIF = "silent_no_notif"
        private const val KEY_DND_PROTECT_WHATSAPP = "dnd_protect_whatsapp"
        private const val KEY_REALTIME_TAG_ALERTS = "realtime_tag_alerts"
        private const val KEY_UNKNOWN_CALL_MODE = "unknown_call_mode"
        private const val KEY_AI_ANSWER_SCRIPT = "ai_answer_script"
        private const val KEY_BLOCK_UNKNOWN_WHATSAPP = "block_unknown_whatsapp"
        private const val KEY_WHITELIST_SET = "whitelist_phone_keys"
        private const val KEY_SEEN_TAG_IDS = "seen_tag_ids"
    }
}
