package com.example.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.LocalCallDatabase
import com.example.data.local.LocalScreenedCallEntity
import com.example.data.local.ShieldPreferences
import com.example.util.PhoneNumberUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WhatsAppCallGuardService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg != PKG_WHATSAPP && pkg != PKG_WHATSAPP_BUSINESS) return

        val prefs = ShieldPreferences(applicationContext)
        // Only intercept WhatsApp calls when the device owner explicitly enabled this toggle
        if (!prefs.blockUnknownWhatsApp) return

        if (!isIncomingWhatsAppCall(notification)) return

        val extras = notification.extras ?: return
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawConvTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val callerLabel = rawTitle.ifBlank { rawConvTitle }.ifBlank { "Nomor Asing WhatsApp" }

        // 1. Check if caller matches a saved device contact (by phone number OR saved display name)
        val savedByPhone = DeviceContactsHelper.findSavedContactName(applicationContext, callerLabel)
        val savedByName = DeviceContactsHelper.isDisplayNameInContacts(applicationContext, callerLabel)
        if (savedByPhone != null || savedByName) {
            return
        }

        // 2. Check GateShield whitelist
        val normalizedKey = PhoneNumberUtils.normalizePhoneKey(callerLabel)
        if (normalizedKey.isNotEmpty() && prefs.isWhitelisted(normalizedKey)) {
            return
        }

        // 3. Unknown WhatsApp caller: find Decline / Tolak action and reject call
        val declineAction = notification.actions?.firstOrNull { action ->
            val label = action.title?.toString()?.lowercase().orEmpty()
            DECLINE_KEYWORDS.any { kw -> kw in label }
        }

        var rejected = false
        if (declineAction?.actionIntent != null) {
            try {
                declineAction.actionIntent.send()
                rejected = true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to invoke WhatsApp decline action: ${e.message}")
            }
        }

        if (prefs.silentModeNoNotif) {
            try {
                cancelNotification(sbn.key)
            } catch (_: Exception) {
            }
        }

        if (rejected || prefs.silentModeNoNotif) {
            val display = if (PhoneNumberUtils.isValidPhoneKey(normalizedKey)) {
                PhoneNumberUtils.formatReadablePhone(normalizedKey)
            } else {
                callerLabel.take(30)
            }
            serviceScope.launch {
                try {
                    LocalCallDatabase.getInstance(applicationContext).screenedCallDao().insertCall(
                        LocalScreenedCallEntity(
                            phoneKey = normalizedKey.ifEmpty { "whatsapp_unknown" },
                            displayNumber = "WA: $display".take(30),
                            action = "BLOCKED_WHATSAPP_SILENT",
                            reason = "Panggilan WhatsApp tidak dikenal ditolak atas izin pemilik",
                            silentNoNotif = prefs.silentModeNoNotif,
                            callSource = "VOIP_WHATSAPP",
                            timestampMillis = System.currentTimeMillis(),
                            syncedToCloud = false
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun isIncomingWhatsAppCall(notification: Notification): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) {
            val actions = notification.actions.orEmpty()
            val hasCallActions = actions.any { act ->
                val t = act.title?.toString()?.lowercase().orEmpty()
                DECLINE_KEYWORDS.any { it in t } || ANSWER_KEYWORDS.any { it in t }
            }
            if (hasCallActions) return true
        }
        val text = notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase().orEmpty()
        val hasIncomingHint = INCOMING_TEXT_HINTS.any { it in text }
        val hasDeclineAction = notification.actions.orEmpty().any { act ->
            val t = act.title?.toString()?.lowercase().orEmpty()
            DECLINE_KEYWORDS.any { it in t }
        }
        return hasIncomingHint && hasDeclineAction
    }

    companion object {
        private const val TAG = "WhatsAppCallGuard"
        private const val PKG_WHATSAPP = "com.whatsapp"
        private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

        private val DECLINE_KEYWORDS = listOf("decline", "tolak", "reject", "hang up", "tutup", "abaikan")
        private val ANSWER_KEYWORDS = listOf("answer", "jawab", "accept", "terima")
        private val INCOMING_TEXT_HINTS = listOf(
            "incoming voice call",
            "incoming video call",
            "panggilan suara masuk",
            "panggilan video masuk",
            "whatsapp voice call",
            "whatsapp video call"
        )

        fun isNotificationListenerEnabled(context: Context): Boolean {
            val cn = ComponentName(context, WhatsAppCallGuardService::class.java)
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return flat.split(":").any { it.equals(cn.flattenToString(), ignoreCase = true) }
        }

        fun openNotificationListenerSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }
}
