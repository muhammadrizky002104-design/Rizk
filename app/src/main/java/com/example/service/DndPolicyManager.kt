package com.example.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

object DndPolicyManager {

    fun isDndAccessGranted(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.isNotificationPolicyAccessGranted
    }

    fun openDndSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    /**
     * Configures Android DND to Priority-Only mode while explicitly allowing:
     * - Calls from saved contacts (cellular)
     * - Messages and Conversations (so WhatsApp VoIP calls & chats are NEVER disturbed!)
     * - Alarms & Media
     */
    fun applyWhatsAppSafeDnd(context: Context, enableProtection: Boolean): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.isNotificationPolicyAccessGranted) return false

        return try {
            if (enableProtection) {
                val categories = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                    NotificationManager.Policy.PRIORITY_CATEGORY_MESSAGES or
                    NotificationManager.Policy.PRIORITY_CATEGORY_EVENTS or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or
                            NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA or
                            NotificationManager.Policy.PRIORITY_CATEGORY_SYSTEM
                    } else {
                        0
                    } or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        NotificationManager.Policy.PRIORITY_CATEGORY_CONVERSATIONS
                    } else {
                        0
                    }

                val policy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    NotificationManager.Policy(
                        categories,
                        NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        0,
                        NotificationManager.Policy.CONVERSATION_SENDERS_ANYONE
                    )
                } else {
                    NotificationManager.Policy(
                        categories,
                        NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY
                    )
                }

                manager.notificationPolicy = policy
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else {
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun isPriorityDndActive(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }
}
