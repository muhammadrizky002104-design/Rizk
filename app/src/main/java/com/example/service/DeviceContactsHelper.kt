package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.util.PhoneNumberUtils

data class DeviceContactItem(
    val phoneKey: String,
    val displayNumber: String,
    val savedName: String
)

object DeviceContactsHelper {

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Checks if the incoming phone number exists in the device's saved Contacts.
     * Saved contacts are NEVER blocked by GateShield.
     */
    fun findSavedContactName(context: Context, rawPhoneNumber: String): String? {
        if (!hasContactsPermission(context) || rawPhoneNumber.isBlank()) return null

        val candidates = buildSet {
            add(rawPhoneNumber.trim())
            val key = PhoneNumberUtils.normalizePhoneKey(rawPhoneNumber)
            if (key.isNotEmpty()) {
                add("+$key")
                if (key.startsWith("62")) {
                    add("0${key.drop(2)}")
                }
            }
        }

        for (candidate in candidates) {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(candidate)
            )
            try {
                context.contentResolver.query(
                    lookupUri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                        val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                        if (!name.isNullOrBlank()) return name
                        return "Kontak Tersimpan"
                    }
                }
            } catch (_: SecurityException) {
                return null
            } catch (_: Exception) {
                // Continue trying candidate formats
            }
        }
        return null
    }

    /**
     * Checks whether a display name shown in a VoIP notification (such as WhatsApp)
     * matches a saved contact name on the device.
     */
    fun isDisplayNameInContacts(context: Context, displayName: String): Boolean {
        val clean = displayName.trim()
        if (!hasContactsPermission(context) || clean.isEmpty()) return false
        // If it looks purely like a raw phone number, PhoneLookup already handles it
        val digitCount = clean.count { it.isDigit() }
        if (digitCount >= 6 && clean.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }) {
            return false
        }
        return try {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
                "LOWER(${ContactsContract.Contacts.DISPLAY_NAME}) = LOWER(?)",
                arrayOf(clean),
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Reads saved contacts from the device only when the user explicitly opts in
     * to GateContact directory sync.
     */
    fun readAllDeviceContacts(context: Context, limit: Int = 250): List<DeviceContactItem> {
        if (!hasContactsPermission(context)) return emptyList()
        val result = linkedMapOf<String, DeviceContactItem>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && result.size < limit) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNum = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val key = PhoneNumberUtils.normalizePhoneKey(rawNum)
                    if (name.isNotEmpty() && PhoneNumberUtils.isValidPhoneKey(key) && !result.containsKey(key)) {
                        result[key] = DeviceContactItem(
                            phoneKey = key,
                            displayNumber = PhoneNumberUtils.formatReadablePhone(key),
                            savedName = name.take(60)
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Return whatever was collected safely
        }
        return result.values.toList()
    }
}
