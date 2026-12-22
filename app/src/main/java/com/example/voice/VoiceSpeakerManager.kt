package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceSpeakerManager"

class VoiceSpeakerManager(context: Context) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _voiceHint = MutableStateFlow<String?>(null)
    val voiceHint: StateFlow<String?> = _voiceHint.asStateFlow()

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                isInitialized = status == TextToSpeech.SUCCESS
                if (isInitialized) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _speakingMessageId.value = utteranceId
                        }

                        override fun onDone(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }
                    })
                    tts?.setSpeechRate(0.92f)
                } else {
                    Log.w(TAG, "TextToSpeech initialization returned status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to create TextToSpeech instance", e)
        }
    }

    fun speak(messageId: String, text: String, language: AppLanguage) {
        val engine = tts
        if (!isInitialized || engine == null) {
            _voiceHint.value = if (language == AppLanguage.BAMBARA) {
                "Kumakan kalanyɔrɔ tɛ sɔrɔ nin telefɔni nin kan."
            } else {
                "La synthèse vocale n'est pas disponible sur cet appareil."
            }
            return
        }

        if (_speakingMessageId.value == messageId) {
            stop()
            return
        }

        _voiceHint.value = null
        val selectedResult = selectBestLocale(engine, language)
        if (language == AppLanguage.BAMBARA && !selectedResult) {
            _voiceHint.value =
                "Telefɔni nin bɛ kalan faransikan kumakan na (bamanankan kumakan t'a kɔnɔ fɔlɔ)."
        }

        val cleanText = stripFormattingForSpeech(text)
        _speakingMessageId.value = messageId
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    private fun selectBestLocale(engine: TextToSpeech, language: AppLanguage): Boolean {
        val candidates = if (language == AppLanguage.BAMBARA) {
            listOf(
                Locale.forLanguageTag("bm-ML"),
                Locale.forLanguageTag("bm"),
                Locale.FRENCH,
                Locale.getDefault()
            )
        } else {
            listOf(Locale.FRENCH, Locale.forLanguageTag("fr-ML"), Locale.getDefault())
        }

        var matchedBambara = false
        for (locale in candidates) {
            val availability = engine.isLanguageAvailable(locale)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = locale
                matchedBambara = locale.language.equals("bm", ignoreCase = true)
                break
            }
        }
        return matchedBambara
    }

    private fun stripFormattingForSpeech(raw: String): String =
        raw.replace(Regex("[*_#`>]+"), "")
            .replace(Regex("^\\s*[-•]\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _speakingMessageId.value = null
    }

    fun clearHint() {
        _voiceHint.value = null
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
