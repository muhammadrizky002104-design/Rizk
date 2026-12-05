package com.example.util

import java.util.Locale

object PhoneNumberUtils {

    /**
     * Normalizes any phone number string into a canonical digits-only E.164 key
     * (without leading '+'), defaulting local '08...' / '0...' numbers to country code '62'.
     */
    fun normalizePhoneKey(raw: String, defaultCountryCode: String = "62"): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return ""

        return when {
            hasPlus -> digitsOnly
            digitsOnly.startsWith("00") && digitsOnly.length > 4 -> digitsOnly.drop(2)
            digitsOnly.startsWith("0") && digitsOnly.length >= 6 -> defaultCountryCode + digitsOnly.drop(1)
            else -> digitsOnly
        }
    }

    fun isValidPhoneKey(phoneKey: String): Boolean {
        return phoneKey.length in 4..20 && phoneKey.all { it.isDigit() }
    }

    fun formatReadablePhone(rawOrKey: String): String {
        val key = normalizePhoneKey(rawOrKey)
        if (key.isEmpty()) return rawOrKey.ifBlank { "Nomor Tersembunyi" }
        return if (key.startsWith("62") && key.length >= 9) {
            val rest = key.drop(2)
            val part1 = rest.take(3)
            val part2 = rest.drop(3).take(4)
            val part3 = rest.drop(7)
            listOf("+62 $part1", part2, part3).filter { it.isNotEmpty() }.joinToString("-")
        } else {
            "+$key"
        }
    }

    fun formatMaskedNumber(phoneKey: String): String {
        val key = normalizePhoneKey(phoneKey)
        if (key.length < 6) return "+$key"
        val prefix = key.take(5)
        val suffix = key.takeLast(4)
        return "+${prefix.take(2)} ${prefix.drop(2)}-••••-$suffix"
    }

    fun slugifyTagId(authorUid: String, tagName: String): String {
        val cleanTag = tagName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifEmpty { "tag" }
        val cleanUid = authorUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(28)
        return "${cleanUid}_$cleanTag".take(120)
    }
}
