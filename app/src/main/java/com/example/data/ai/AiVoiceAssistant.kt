package com.example.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

enum class AiVoiceTone(val label: String, val instruction: String) {
    DEFAULT_ABSENT(
        label = "Standar (Tidak Ada)",
        instruction = "Buat variasi singkat dan sopan dalam Bahasa Indonesia yang menyampaikan bahwa pemilik nomor sedang tidak ada dan tidak bisa menerima panggilan saat ini, mirip dengan: 'Mohon maaf, orangnya sudah tidak ada.'"
    ),
    POLITE_FORMAL(
        label = "Formal & Sopan",
        instruction = "Buat kalimat penjawab telepon otomatis berbahasa Indonesia yang sangat sopan dan profesional, menyampaikan bahwa pemilik nomor sedang tidak ada di tempat dan meminta penelepon menghubungi lewat pesan jika penting."
    ),
    ANTI_SPAM_FIRM(
        label = "Tegas Anti-Spam",
        instruction = "Buat kalimat penjawab telepon otomatis berbahasa Indonesia yang singkat dan tegas untuk nomor tidak dikenal/spam, menyampaikan bahwa pemilik nomor tidak ada dan tidak menerima panggilan dari nomor yang belum tersimpan."
    )
}

class AiVoiceAssistant {

    private val sharedSystemInstruction = content {
        text(
            "Anda adalah asisten suara penjawab telepon otomatis berbahasa Indonesia untuk aplikasi GateShield. " +
                "Keluarkan HANYA 1 hingga 2 kalimat lisan yang natural, jelas diucapkan oleh Text-to-Speech, tanpa tanda kutip, tanpa emoji, dan maksimal 220 karakter."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 256
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    suspend fun generateVoiceScript(tone: AiVoiceTone): Result<String> {
        return try {
            val generated = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(tone.instruction).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString().trim().removeSurrounding("\"").take(280)
            }
            if (generated.isNotBlank()) {
                Result.success(generated)
            } else {
                Result.failure(IllegalStateException("AI mengembalikan respons kosong."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI script generation timed out", e)
            Result.failure(Exception("Waktu generasi AI habis. Silakan coba lagi.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            Result.failure(e)
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private companion object {
        const val TAG = "AiVoiceAssistant"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
