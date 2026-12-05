package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

object AiCallResponderManager {

    private const val TAG = "AiCallResponder"
    const val DEFAULT_AI_SCRIPT = "Mohon maaf, orangnya sudah tidak ada."
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun hasAnswerCallPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ANSWER_PHONE_CALLS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
    }

    /**
     * Speaks the AI message immediately on the device speaker so the user can test
     * and verify the Indonesian AI voice message.
     */
    fun speakPreview(context: Context, script: String, onFinished: () -> Unit = {}) {
        val text = script.trim().ifEmpty { DEFAULT_AI_SCRIPT }
        speakWithTts(
            context = context.applicationContext,
            text = text,
            forActiveCall = false,
            onDone = onFinished
        )
    }

    /**
     * Automatically answers an incoming REGULAR cellular call (never WhatsApp)
     * and speaks the AI Indonesian response via TextToSpeech.
     */
    fun answerAndSpeakRegularCall(context: Context, script: String, autoHangUpAfter: Boolean = true) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !hasAnswerCallPermission(appContext)) {
            Log.w(TAG, "ANSWER_PHONE_CALLS permission missing or Android < 8.0")
            return
        }

        scope.launch {
            try {
                // Give TelecomManager a brief moment to register the ringing call state
                delay(700L)
                val telecom = appContext.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                if (telecom != null) {
                    @Suppress("DEPRECATION")
                    telecom.acceptRingingCall()
                }
                delay(1200L)

                val message = script.trim().ifEmpty { DEFAULT_AI_SCRIPT }
                speakWithTts(
                    context = appContext,
                    text = message,
                    forActiveCall = true,
                    onDone = {
                        if (autoHangUpAfter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            scope.launch {
                                delay(600L)
                                try {
                                    @Suppress("DEPRECATION")
                                    telecom?.endCall()
                                } catch (e: SecurityException) {
                                    Log.w(TAG, "Unable to end call: ${e.message}")
                                }
                            }
                        }
                    }
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException answering call: ${e.message}")
            } catch (e: Exception) {
                Log.e(TAG, "Error answering regular call with AI voice", e)
            }
        }
    }

    private fun speakWithTts(
        context: Context,
        text: String,
        forActiveCall: Boolean,
        onDone: () -> Unit
    ) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val previousMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        val previousSpeaker = audioManager?.isSpeakerphoneOn ?: false

        var ttsRef: TextToSpeech? = null
        ttsRef = TextToSpeech(context) { status ->
            val tts = ttsRef ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
                tts.shutdown()
                onDone()
                return@TextToSpeech
            }

            val idLocale = Locale.forLanguageTag("id-ID")
            val langResult = tts.setLanguage(idLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault())
            }
            tts.setSpeechRate(0.95f)
            tts.setPitch(1.0f)

            val usage = if (forActiveCall) {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            } else {
                AudioAttributes.USAGE_MEDIA
            }
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )

            if (forActiveCall && audioManager != null) {
                try {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                } catch (_: Exception) {
                }
            }

            val utteranceId = UUID.randomUUID().toString()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}

                override fun onDone(id: String?) {
                    restoreAudioAndShutdown(tts, audioManager, forActiveCall, previousMode, previousSpeaker)
                    onDone()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    restoreAudioAndShutdown(tts, audioManager, forActiveCall, previousMode, previousSpeaker)
                    onDone()
                }
            })

            val params = Bundle().apply {
                if (forActiveCall) {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_VOICE_CALL)
                }
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    private fun restoreAudioAndShutdown(
        tts: TextToSpeech,
        audioManager: AudioManager?,
        forActiveCall: Boolean,
        previousMode: Int,
        previousSpeaker: Boolean
    ) {
        if (forActiveCall && audioManager != null) {
            try {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = previousSpeaker
                audioManager.mode = previousMode
            } catch (_: Exception) {
            }
        }
        try {
            tts.shutdown()
        } catch (_: Exception) {
        }
    }
}
