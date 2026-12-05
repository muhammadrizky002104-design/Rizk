package com.example.service

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.data.local.LocalCallDatabase
import com.example.data.local.LocalScreenedCallEntity
import com.example.data.local.ShieldPreferences
import com.example.data.local.UnknownCallMode
import com.example.util.PhoneNumberUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GateShieldCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val handle = callDetails.handle
        val scheme = handle?.scheme?.lowercase()

        // WhatsApp and VoIP calls are never answered by AI voice or screened here.
        if (scheme != null && scheme != "tel") {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val prefs = ShieldPreferences(applicationContext)
        val rawNumber = handle?.schemeSpecificPart.orEmpty()
        val phoneKey = PhoneNumberUtils.normalizePhoneKey(rawNumber)
        val displayNumber = if (rawNumber.isBlank()) "Nomor Tersembunyi" else PhoneNumberUtils.formatReadablePhone(rawNumber)

        // 1. Saved device contacts are NEVER blocked or answered by AI.
        val savedContactName = DeviceContactsHelper.findSavedContactName(applicationContext, rawNumber)
        if (savedContactName != null) {
            respondToCall(
                callDetails,
                buildCallResponse(
                    disallow = false,
                    reject = false,
                    silence = false,
                    skipNotif = false
                )
            )
            recordCallEvent(
                phoneKey = phoneKey.ifEmpty { "saved_contact" },
                displayNumber = "$savedContactName ($displayNumber)",
                action = "ALLOWED_CONTACT",
                reason = "Tersimpan di kontak perangkat",
                silentNoNotif = false,
                callSource = "CELLULAR"
            )
            return
        }

        // 2. User-pinned whitelist is NEVER blocked.
        if (phoneKey.isNotEmpty() && prefs.isWhitelisted(phoneKey)) {
            respondToCall(
                callDetails,
                buildCallResponse(
                    disallow = false,
                    reject = false,
                    silence = false,
                    skipNotif = false
                )
            )
            recordCallEvent(
                phoneKey = phoneKey,
                displayNumber = displayNumber,
                action = "ALLOWED_WHITELIST",
                reason = "Nomor di daftar putih GateShield",
                silentNoNotif = false,
                callSource = "CELLULAR"
            )
            return
        }

        // 3. Unknown regular cellular caller: apply user's selected mode
        val effectiveMode = if (!prefs.autoBlockUnknown && prefs.unknownCallMode == UnknownCallMode.SILENT_BLOCK) {
            UnknownCallMode.ALLOW
        } else {
            prefs.unknownCallMode
        }

        when (effectiveMode) {
            UnknownCallMode.AI_VOICE_ANSWER -> {
                if (AiCallResponderManager.hasAnswerCallPermission(applicationContext)) {
                    respondToCall(
                        callDetails,
                        buildCallResponse(
                            disallow = false,
                            reject = false,
                            silence = true,
                            skipNotif = false
                        )
                    )
                    val script = prefs.aiAnswerScript
                    AiCallResponderManager.answerAndSpeakRegularCall(
                        context = applicationContext,
                        script = script
                    )
                    recordCallEvent(
                        phoneKey = phoneKey.ifEmpty { "private_number" },
                        displayNumber = displayNumber,
                        action = "AI_ANSWERED_CELLULAR",
                        reason = "Dijawab otomatis suara AI: \"${script.take(60)}\"",
                        silentNoNotif = false,
                        callSource = "CELLULAR"
                    )
                } else {
                    // Fallback to silent block if ANSWER_PHONE_CALLS was revoked
                    rejectSilently(callDetails, prefs, phoneKey, displayNumber)
                }
            }

            UnknownCallMode.SILENT_BLOCK -> {
                rejectSilently(callDetails, prefs, phoneKey, displayNumber)
            }

            UnknownCallMode.ALLOW -> {
                respondToCall(callDetails, CallResponse.Builder().build())
            }
        }
    }

    private fun rejectSilently(
        callDetails: Call.Details,
        prefs: ShieldPreferences,
        phoneKey: String,
        displayNumber: String
    ) {
        val skipNotif = prefs.silentModeNoNotif
        val response = buildCallResponse(
            disallow = true,
            reject = true,
            silence = true,
            skipNotif = skipNotif
        )

        respondToCall(callDetails, response)

        recordCallEvent(
            phoneKey = phoneKey.ifEmpty { "private_number" },
            displayNumber = displayNumber,
            action = "BLOCKED_SILENT",
            reason = "Tidak tersimpan di kontak • Diblokir senyap tanpa notifikasi",
            silentNoNotif = skipNotif,
            callSource = "CELLULAR"
        )
    }

    private fun buildCallResponse(
        disallow: Boolean,
        reject: Boolean,
        silence: Boolean,
        skipNotif: Boolean
    ): CallResponse {
        val builder = CallResponse.Builder()
            .setDisallowCall(disallow)
            .setRejectCall(reject)
            .setSkipNotification(skipNotif)
            .setSkipCallLog(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setSilenceCall(silence)
        }
        return builder.build()
    }

    private fun recordCallEvent(
        phoneKey: String,
        displayNumber: String,
        action: String,
        reason: String,
        silentNoNotif: Boolean,
        callSource: String
    ) {
        serviceScope.launch {
            try {
                val dao = LocalCallDatabase.getInstance(applicationContext).screenedCallDao()
                dao.insertCall(
                    LocalScreenedCallEntity(
                        phoneKey = phoneKey,
                        displayNumber = displayNumber,
                        action = action,
                        reason = reason,
                        silentNoNotif = silentNoNotif,
                        callSource = callSource,
                        timestampMillis = System.currentTimeMillis(),
                        syncedToCloud = false
                    )
                )
            } catch (_: Exception) {
                // Never crash CallScreeningService
            }
        }
    }

    companion object {
        fun isCallScreeningRoleHeld(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true &&
                    roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
            } else {
                false
            }
        }
    }
}
