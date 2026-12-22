package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AudioFailureCategory
import com.example.ai.AudioTranscriptionOutcome
import com.example.ai.GeminiChatService
import com.example.data.local.IkaDatabase
import com.example.data.model.AppLanguage
import com.example.data.model.ConversationEntity
import com.example.data.model.MessageEntity
import com.example.data.model.QuickTopic
import com.example.data.repository.ChatRepository
import com.example.voice.AudioDiagnostics
import com.example.voice.RecordedAudioPlayer
import com.example.voice.RecordedAudioResult
import com.example.voice.RecorderStartError
import com.example.voice.VoiceRecorderManager
import com.example.voice.VoiceSpeakerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "ChatViewModel"

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data object Loading : AiGenerationState
    data class Streaming(val partialText: String) : AiGenerationState
    data class Error(
        val message: String,
        val canRetry: Boolean = true,
        val suggestTextInput: Boolean = false
    ) : AiGenerationState
}

/**
 * In-memory voice draft kept OUTSIDE Room chat history so failed or repeated
 * voice attempts never pollute conversations with duplicate error bubbles.
 */
sealed interface VoiceDraftState {
    data object None : VoiceDraftState

    data class Transcribing(
        val recordingId: String,
        val audioFile: File,
        val durationMs: Long
    ) : VoiceDraftState

    data class ReadyForReview(
        val recordingId: String,
        val audioFile: File,
        val durationMs: Long,
        val transcript: String,
        val detectedLanguage: String,
        val isLowConfidence: Boolean = false,
        val confidence: String = "medium",
        val diagnostics: AudioDiagnostics? = null,
        val diagnosticSummary: String? = null
    ) : VoiceDraftState

    data class FailedToUnderstand(
        val recordingId: String,
        val audioFile: File,
        val durationMs: Long,
        val message: String,
        val diagnostics: AudioDiagnostics? = null,
        val diagnosticSummary: String? = null
    ) : VoiceDraftState
}

data class ChatUiState(
    val activeConversationId: String? = null,
    val language: AppLanguage = AppLanguage.BAMBARA,
    val largeText: Boolean = false,
    val autoSpeak: Boolean = false,
    val inputText: String = "",
    val generationState: AiGenerationState = AiGenerationState.Idle,
    val voiceDraft: VoiceDraftState = VoiceDraftState.None,
    val voiceStatusBanner: String? = null,
    val userNotice: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val database = IkaDatabase.getInstance(application)
    private val repository = ChatRepository(database.ikaDao(), application)
    private val geminiService = GeminiChatService()
    private val recorder = VoiceRecorderManager(application)
    private val draftPlayer = RecordedAudioPlayer()
    private val speaker = VoiceSpeakerManager(application)

    // Single-flight atomic guards prevent duplicate transcription or duplicate message sends.
    private val isProcessingRecording = AtomicBoolean(false)
    private val processedRecordingIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val isSendingMessage = AtomicBoolean(false)

    private val initialPrefs = repository.loadPreferences()
    private val _uiState = MutableStateFlow(
        ChatUiState(
            language = initialPrefs.language,
            largeText = initialPrefs.largeText,
            autoSpeak = initialPrefs.autoSpeak
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val activeConvIdFlow = MutableStateFlow<String?>(null)

    val conversations: StateFlow<List<ConversationEntity>> = repository.conversations
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val messages: StateFlow<List<MessageEntity>> = activeConvIdFlow
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val isRecording: StateFlow<Boolean> = recorder.isRecording
    val recordingAmplitude: StateFlow<Float> = recorder.amplitude
    val recordingElapsedMs: StateFlow<Long> = recorder.elapsedMs
    val isPlayingDraftAudio: StateFlow<Boolean> = draftPlayer.isPlaying
    val speakingMessageId: StateFlow<String?> = speaker.speakingMessageId
    val voiceHint: StateFlow<String?> = speaker.voiceHint

    private var lastRetryPrompt: String? = null

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value) }
    }

    fun startNewConversation() {
        speaker.stop()
        clearVoiceDraftAndDeleteFile()
        if (isRecording.value) recorder.stopAndDiscard()
        activeConvIdFlow.value = null
        lastRetryPrompt = null
        _uiState.update {
            it.copy(
                activeConversationId = null,
                inputText = "",
                generationState = AiGenerationState.Idle,
                voiceStatusBanner = null,
                userNotice = null
            )
        }
    }

    fun selectConversation(conversationId: String) {
        speaker.stop()
        clearVoiceDraftAndDeleteFile()
        if (isRecording.value) recorder.stopAndDiscard()
        activeConvIdFlow.value = conversationId
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                generationState = AiGenerationState.Idle,
                voiceStatusBanner = null,
                userNotice = null
            )
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
            if (activeConvIdFlow.value == conversationId) {
                startNewConversation()
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == AppLanguage.BAMBARA) {
            AppLanguage.FRENCH
        } else {
            AppLanguage.BAMBARA
        }
        setLanguage(next)
    }

    fun setLanguage(language: AppLanguage) {
        repository.saveLanguage(language)
        _uiState.update { it.copy(language = language) }
    }

    fun toggleLargeText() {
        val next = !_uiState.value.largeText
        repository.saveLargeText(next)
        _uiState.update { it.copy(largeText = next) }
    }

    fun toggleAutoSpeak() {
        val next = !_uiState.value.autoSpeak
        repository.saveAutoSpeak(next)
        if (!next) speaker.stop()
        _uiState.update { it.copy(autoSpeak = next) }
    }

    fun sendQuickTopic(topic: QuickTopic) {
        val prompt = if (_uiState.value.language == AppLanguage.BAMBARA) {
            topic.promptBm
        } else {
            topic.promptFr
        }
        sendTextMessage(prompt)
    }

    fun sendTextMessage(overrideText: String? = null, fromVoiceInput: Boolean = false) {
        val text = (overrideText ?: _uiState.value.inputText).trim()
        if (text.isEmpty()) return
        if (!isSendingMessage.compareAndSet(false, true)) return

        speaker.stop()
        val language = _uiState.value.language
        lastRetryPrompt = text
        _uiState.update {
            it.copy(
                inputText = if (overrideText == null) "" else it.inputText,
                generationState = AiGenerationState.Loading,
                userNotice = null
            )
        }

        viewModelScope.launch {
            try {
                val convId = ensureConversation(text, language)
                val history = repository.getMessagesOnce(convId)
                val userMsg = MessageEntity(
                    conversationId = convId,
                    role = "user",
                    content = text,
                    isVoiceInput = fromVoiceInput,
                    languageCode = language.code
                )
                repository.saveMessage(userMsg)
                if (history.isEmpty()) {
                    repository.renameConversationIfFirst(convId, text)
                }

                val reply = geminiService.streamTextReply(
                    history = history,
                    userMessage = text,
                    language = language,
                    onChunk = { partial ->
                        _uiState.update { it.copy(generationState = AiGenerationState.Streaming(partial)) }
                    }
                )

                if (reply.isNotBlank()) {
                    val modelMsg = MessageEntity(
                        conversationId = convId,
                        role = "model",
                        content = reply.trim(),
                        languageCode = language.code
                    )
                    repository.saveMessage(modelMsg)
                    _uiState.update { it.copy(generationState = AiGenerationState.Idle) }
                    if (_uiState.value.autoSpeak) {
                        speaker.speak(modelMsg.id, modelMsg.content, language)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            generationState = AiGenerationState.Error(
                                if (language == AppLanguage.BAMBARA) {
                                    "Jaabi ma sɔrɔ. Aw ye seginkanni kɛ."
                                } else {
                                    "La réponse est vide. Veuillez réessayer."
                                }
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini text generation timed out", e)
                _uiState.update {
                    it.copy(
                        generationState = AiGenerationState.Error(
                            if (language == AppLanguage.BAMBARA) {
                                "Waati tɛmɛna. Aw ka rezɔ lajɛ ka seginkanni kɛ."
                            } else {
                                "Délai dépassé. Vérifiez votre connexion et réessayez."
                            }
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini text generation failed", e)
                _uiState.update {
                    it.copy(
                        generationState = AiGenerationState.Error(formatErrorMessage(e, language))
                    )
                }
            } finally {
                isSendingMessage.set(false)
            }
        }
    }

    fun translateMessage(message: MessageEntity) {
        val targetLang = if (message.languageCode == AppLanguage.BAMBARA.code) {
            AppLanguage.FRENCH
        } else {
            AppLanguage.BAMBARA
        }
        val prompt = if (targetLang == AppLanguage.FRENCH) {
            "Traduis fidèlement et simplement ce texte en français clair, sans rien inventer ni ajouter de long commentaire :\n\n${message.content}"
        } else {
            "Nin sɛbɛnni nin bayɛlɛma bamanankan nɔgɔman ni tiɲɛ na, kana fɛn wɛrɛ fara a kan :\n\n${message.content}"
        }
        setLanguage(targetLang)
        sendTextMessage(prompt)
    }

    fun startVoiceRecording() {
        if (isProcessingRecording.get() || isSendingMessage.get()) return
        speaker.stop()
        clearVoiceDraftAndDeleteFile()
        val lang = _uiState.value.language
        val error = recorder.start(viewModelScope) { expiredId ->
            stopAndTranscribeRecording(expectedRecordingId = expiredId)
        }
        if (error == null) {
            _uiState.update {
                it.copy(
                    userNotice = null,
                    voiceStatusBanner = if (lang == AppLanguage.BAMBARA) {
                        "Kumakan minɛni daminɛna… Aw ye 'A jɔ' digi ni aw banna."
                    } else {
                        "Enregistrement démarré… Appuyez sur Stop quand vous avez fini."
                    }
                )
            }
        } else if (error != RecorderStartError.AlreadyRecording) {
            val message = when (error) {
                RecorderStartError.PermissionDenied ->
                    if (lang == AppLanguage.BAMBARA) {
                        "Mikro sira ma di (RECORD_AUDIO). Aw ye sira di telefɔni labɛn na wala ka sɛbɛnni kɛ."
                    } else {
                        "Permission microphone refusée (RECORD_AUDIO). Autorisez-la dans les paramètres ou écrivez en texte."
                    }
                RecorderStartError.UnsupportedFormat ->
                    if (lang == AppLanguage.BAMBARA) {
                        "Nin telefɔni nin kumakan-minɛcogo (audio/wav PCM) tɛ sɔrɔ. Aw bɛ se ka sɛbɛnni kɛ."
                    } else {
                        "Format audio non pris en charge (audio/wav PCM) sur cet appareil. Utilisez le texte."
                    }
                RecorderStartError.Unavailable, RecorderStartError.AlreadyRecording ->
                    if (lang == AppLanguage.BAMBARA) {
                        "Mikro ma se ka da. Aw ye sira di mikro ma wala aw ka sɛbɛnni kɛ."
                    } else {
                        "Impossible de démarrer le microphone. Vérifiez l'autorisation ou écrivez en texte."
                    }
            }
            _uiState.update { it.copy(userNotice = message, voiceStatusBanner = null) }
        }
    }

    fun cancelVoiceRecording() {
        recorder.stopAndDiscard()
        val lang = _uiState.value.language
        _uiState.update {
            it.copy(
                voiceStatusBanner = null,
                userNotice = if (lang == AppLanguage.BAMBARA) {
                    "Kumakan minɛni dabila."
                } else {
                    "Enregistrement annulé."
                }
            )
        }
    }

    fun stopAndTranscribeRecording(expectedRecordingId: String? = null) {
        if (!isProcessingRecording.compareAndSet(false, true)) {
            Log.w(TAG, "Ignored duplicate stopAndTranscribeRecording() while already processing")
            return
        }
        val language = _uiState.value.language
        _uiState.update {
            it.copy(
                voiceStatusBanner = if (language == AppLanguage.BAMBARA) {
                    "Kumakan minɛni bɛ ka labɛn…"
                } else {
                    "Finalisation de l'enregistrement audio…"
                }
            )
        }

        viewModelScope.launch {
            val result = try {
                recorder.stopAndKeepAudio(expectedRecordingId)
            } catch (e: CancellationException) {
                isProcessingRecording.set(false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error finalizing AudioRecord WAV", e)
                RecordedAudioResult.EmptyOrFailed(e.javaClass.simpleName)
            }

            val audioSuccess = when (result) {
                is RecordedAudioResult.Success -> result
                RecordedAudioResult.AlreadyStopped -> {
                    isProcessingRecording.set(false)
                    _uiState.update { it.copy(voiceStatusBanner = null) }
                    return@launch
                }
                is RecordedAudioResult.TooShort -> {
                    isProcessingRecording.set(false)
                    _uiState.update {
                        it.copy(
                            voiceStatusBanner = null,
                            userNotice = if (language == AppLanguage.BAMBARA) {
                                "Kumakan ka surun kojugu (${result.durationMs} ms). Aw ye kuma dɔɔnin ka jan."
                            } else {
                                "Enregistrement trop court (${result.durationMs} ms). Parlez un peu plus longtemps."
                            }
                        )
                    }
                    return@launch
                }
                is RecordedAudioResult.TooLarge -> {
                    isProcessingRecording.set(false)
                    val mb = result.byteCount / (1024.0 * 1024.0)
                    _uiState.update {
                        it.copy(
                            voiceStatusBanner = null,
                            userNotice = if (language == AppLanguage.BAMBARA) {
                                "Kumakan ka jan kojugu (%.1f MB). Aw k'a fɔ surun wala ka sɛbɛnni kɛ.".format(mb)
                            } else {
                                "Fichier audio trop volumineux (%.1f MB). Faites un message plus court ou écrivez.".format(mb)
                            }
                        )
                    }
                    return@launch
                }
                is RecordedAudioResult.InvalidContainer -> {
                    isProcessingRecording.set(false)
                    val summary = result.diagnostics.toSummary()
                    _uiState.update {
                        it.copy(
                            voiceStatusBanner = null,
                            userNotice = if (language == AppLanguage.BAMBARA) {
                                "Audio fili (RIFF/WAVE t'a la : $summary). Aw ye seginkanni kɛ wala ka sɛbɛnni kɛ."
                            } else {
                                "Fichier audio invalide (en-tête RIFF/WAVE absent : $summary). Réenregistrez ou écrivez."
                            }
                        )
                    }
                    return@launch
                }
                is RecordedAudioResult.EmptyOrFailed -> {
                    isProcessingRecording.set(false)
                    _uiState.update {
                        it.copy(
                            voiceStatusBanner = null,
                            userNotice = if (language == AppLanguage.BAMBARA) {
                                "Mikro fili kɛra (${result.detail}). Aw ye seginkanni kɛ wala ka sɛbɛnni kɛ."
                            } else {
                                "Erreur matérielle/capture micro (${result.detail}). Réessayez ou écrivez."
                            }
                        )
                    }
                    return@launch
                }
            }

            // Prevent duplicate automatic processing of the exact same recording ID.
            if (!processedRecordingIds.add(audioSuccess.recordingId)) {
                Log.w(TAG, "Ignored duplicate recording submission for id=${audioSuccess.recordingId}")
                audioSuccess.file.delete()
                isProcessingRecording.set(false)
                _uiState.update { it.copy(voiceStatusBanner = null) }
                return@launch
            }

            runAudioTranscription(
                recordingId = audioSuccess.recordingId,
                audioFile = audioSuccess.file,
                audioBytes = audioSuccess.bytes,
                durationMs = audioSuccess.durationMs,
                mimeType = audioSuccess.mimeType,
                diagnostics = audioSuccess.diagnostics,
                language = language
            )
        }
    }

    /**
     * Explicitly lets the user re-send the EXACT same recorded audio file to Gemini
     * (for example after a temporary network drop or unclear result).
     */
    fun resendCurrentDraftAudio() {
        val draft = _uiState.value.voiceDraft
        val (recordingId, file, durationMs, diagnostics) = when (draft) {
            is VoiceDraftState.FailedToUnderstand -> DraftResendInfo(draft.recordingId, draft.audioFile, draft.durationMs, draft.diagnostics)
            is VoiceDraftState.ReadyForReview -> DraftResendInfo(draft.recordingId, draft.audioFile, draft.durationMs, draft.diagnostics)
            else -> return
        }
        if (!isProcessingRecording.compareAndSet(false, true)) {
            Log.w(TAG, "Ignored duplicate resendCurrentDraftAudio() while already processing")
            return
        }
        val language = _uiState.value.language
        draftPlayer.stop()
        if (!file.exists() || file.length() <= 200L) {
            isProcessingRecording.set(false)
            _uiState.update {
                it.copy(
                    userNotice = if (language == AppLanguage.BAMBARA) {
                        "Kumakan kɔrɔ tɛ sɔrɔ tugun. Aw ye seginkanni kɛ."
                    } else {
                        "L'enregistrement n'est plus disponible. Veuillez réenregistrer."
                    }
                )
            }
            return
        }
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            Log.e(TAG, "Unable to re-read draft audio file", e)
            isProcessingRecording.set(false)
            return
        }
        val mime = diagnostics?.mimeType ?: if (file.extension.equals("m4a", ignoreCase = true)) "audio/mp4" else "audio/wav"
        Log.d(TAG, "Resending draft audio: id=$recordingId bytes=${bytes.size} mime=$mime")
        runAudioTranscription(
            recordingId = recordingId,
            audioFile = file,
            audioBytes = bytes,
            durationMs = durationMs,
            mimeType = mime,
            diagnostics = diagnostics,
            language = language
        )
    }

    private data class DraftResendInfo(
        val recordingId: String,
        val file: File,
        val durationMs: Long,
        val diagnostics: AudioDiagnostics?
    )

    private fun runAudioTranscription(
        recordingId: String,
        audioFile: File,
        audioBytes: ByteArray,
        durationMs: Long,
        mimeType: String,
        diagnostics: AudioDiagnostics?,
        language: AppLanguage
    ) {
        _uiState.update {
            it.copy(
                voiceStatusBanner = if (language == AppLanguage.BAMBARA) {
                    "Kumakan minɛni jɔra. A bɛ ka sɛbɛnni lajɛ…"
                } else {
                    "Enregistrement arrêté. Transcription en cours…"
                },
                voiceDraft = VoiceDraftState.Transcribing(
                    recordingId = recordingId,
                    audioFile = audioFile,
                    durationMs = durationMs
                ),
                userNotice = null
            )
        }

        viewModelScope.launch {
            try {
                when (
                    val outcome = geminiService.transcribeAudioOnly(
                        audioBytes = audioBytes,
                        mimeType = mimeType,
                        recordingId = recordingId
                    )
                ) {
                    is AudioTranscriptionOutcome.Success -> {
                        val summary = diagnostics?.toSummary(outcome.modelUsed)
                            ?: "${outcome.modelUsed} · conf:${outcome.confidence}"
                        Log.d(TAG, "Transcription ready: id=$recordingId lowConf=${outcome.isLowConfidence} $summary")
                        _uiState.update {
                            it.copy(
                                voiceStatusBanner = null,
                                voiceDraft = VoiceDraftState.ReadyForReview(
                                    recordingId = recordingId,
                                    audioFile = audioFile,
                                    durationMs = durationMs,
                                    transcript = outcome.transcript,
                                    detectedLanguage = outcome.detectedLanguage,
                                    isLowConfidence = outcome.isLowConfidence,
                                    confidence = outcome.confidence,
                                    diagnostics = diagnostics,
                                    diagnosticSummary = summary
                                )
                            )
                        }
                    }

                    is AudioTranscriptionOutcome.UnclearSpeech -> {
                        val micMuted = diagnostics?.isMicMuted == true
                        val clientSilenced = diagnostics?.isClientSilenced == true
                        val hasVoice = diagnostics?.hasRealVoiceSignal == true
                        val looksSilent = diagnostics?.looksSilent == true
                        val diagLine = buildString {
                            append(diagnostics?.toSummary(outcome.modelUsed) ?: outcome.modelUsed)
                            append(" · lang:${outcome.detectedLanguage} · conf:${outcome.confidence}")
                            if (!outcome.finishReason.isNullOrBlank()) append(" · finish:${outcome.finishReason}")
                        }
                        val message = when {
                            clientSilenced -> if (language == AppLanguage.BAMBARA) {
                                "App wɛrɛ bɛ ka mikro minɛ (silenced by OS). Aw ye app tɔw datugu ka seginkanni kɛ."
                            } else {
                                "Une autre application occupe le microphone (coupé par Android). Fermez-la, réenregistrez ou écrivez."
                            }
                            micMuted -> if (language == AppLanguage.BAMBARA) {
                                "Mikro datugulen don (muet). Aw ye mikro da ka seginkanni kɛ, wala sɛbɛnni kɛ."
                            } else {
                                "Le microphone est coupé (muet). Réactivez le micro, réenregistrez ou écrivez."
                            }
                            hasVoice -> if (language == AppLanguage.BAMBARA) {
                                "Mikro ye aw kan minɛ ka ɲɛ, nka Gemini ma se k'a sɛbɛn (${outcome.reason}). Aw k'a lamɛn, ci kokura, wala sɛbɛnni kɛ."
                            } else {
                                "Voix bien captée par le micro, mais Gemini n'a pas pu la transcrire (${outcome.reason}). Écoutez, renvoyez ou écrivez."
                            }
                            looksSilent -> if (language == AppLanguage.BAMBARA) {
                                "Mikro kumakan ma sɔrɔ (silɛnsi). Aw ye mikro lajɛ, aw ye seginkanni kɛ, wala ka sɛbɛnni kɛ."
                            } else {
                                "Aucun signal vocal capté par le micro (silence numérique). Vérifiez le micro, réenregistrez ou écrivez."
                            }
                            language == AppLanguage.BAMBARA ->
                                "Kumakan ma faamu ka ɲɛ (${outcome.reason}). Aw k'a lamɛn, seginkanni kɛ, wala sɛbɛnni kɛ."
                            else ->
                                "Audio non compris clairement (${outcome.reason}). Écoutez, renvoyez, réenregistrez ou écrivez."
                        }
                        _uiState.update {
                            it.copy(
                                voiceStatusBanner = null,
                                voiceDraft = VoiceDraftState.FailedToUnderstand(
                                    recordingId = recordingId,
                                    audioFile = audioFile,
                                    durationMs = durationMs,
                                    message = message,
                                    diagnostics = diagnostics,
                                    diagnosticSummary = diagLine
                                )
                            )
                        }
                    }

                    is AudioTranscriptionOutcome.EmptyModelResponse -> {
                        val reasonTag = listOfNotNull(
                            outcome.finishReason?.let { "finish:$it" },
                            outcome.blockReason?.let { "block:$it" }
                        ).joinToString(" · ").ifBlank { "no_text_returned" }
                        val micMuted = diagnostics?.isMicMuted == true
                        val clientSilenced = diagnostics?.isClientSilenced == true
                        val looksSilent = diagnostics?.looksSilent == true
                        val diagLine = "${diagnostics?.toSummary(outcome.modelUsed) ?: outcome.modelUsed} · $reasonTag"
                        val message = when {
                            clientSilenced -> if (language == AppLanguage.BAMBARA) {
                                "App wɛrɛ bɛ ka mikro minɛ (OS silenced), jaabi gansan bɔra ($reasonTag). Aw ye app tɔw datugu."
                            } else {
                                "Microphone occupé/coupé par Android et réponse vide ($reasonTag). Fermez les autres apps audio ou écrivez."
                            }
                            micMuted -> if (language == AppLanguage.BAMBARA) {
                                "Mikro datugulen don (muet), jaabi gansan bɔra ($reasonTag). Aw ye mikro da ka seginkanni kɛ."
                            } else {
                                "Micro coupé (muet) et réponse vide du modèle ($reasonTag). Réactivez le micro ou écrivez."
                            }
                            looksSilent -> if (language == AppLanguage.BAMBARA) {
                                "Mikro kumakan ma sɔrɔ (silɛnsi), jaabi gansan bɔra ($reasonTag). Aw ye mikro lajɛ wala sɛbɛnni kɛ."
                            } else {
                                "Audio silencieux et réponse vide du modèle ($reasonTag). Vérifiez le micro ou écrivez."
                            }
                            language == AppLanguage.BAMBARA ->
                                "Serveur jaabi gansan bɔra ($reasonTag). Aw k'a ci kokura wala sɛbɛnni kɛ."
                            else ->
                                "Le modèle Gemini a renvoyé une réponse vide ($reasonTag). Ce n'est pas un échec de parole — renvoyez ou écrivez."
                        }
                        _uiState.update {
                            it.copy(
                                voiceStatusBanner = null,
                                voiceDraft = VoiceDraftState.FailedToUnderstand(
                                    recordingId = recordingId,
                                    audioFile = audioFile,
                                    durationMs = durationMs,
                                    message = message,
                                    diagnostics = diagnostics,
                                    diagnosticSummary = diagLine
                                )
                            )
                        }
                    }

                    is AudioTranscriptionOutcome.ApiFailure -> {
                        val diagLine = "${diagnostics?.toSummary(outcome.modelUsed) ?: outcome.modelUsed.orEmpty()} · ${outcome.category.name}: ${outcome.detail.take(120)}"
                        val message = formatAudioApiFailureMessage(outcome.category, language)
                        _uiState.update {
                            it.copy(
                                voiceStatusBanner = null,
                                voiceDraft = VoiceDraftState.FailedToUnderstand(
                                    recordingId = recordingId,
                                    audioFile = audioFile,
                                    durationMs = durationMs,
                                    message = message,
                                    diagnostics = diagnostics,
                                    diagnosticSummary = diagLine.trimStart(' ', '·')
                                )
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected audio transcription pipeline error (id=$recordingId)", e)
                val diagLine = "${diagnostics?.toSummary() ?: mimeType} · ${e.javaClass.simpleName}"
                _uiState.update {
                    it.copy(
                        voiceStatusBanner = null,
                        voiceDraft = VoiceDraftState.FailedToUnderstand(
                            recordingId = recordingId,
                            audioFile = audioFile,
                            durationMs = durationMs,
                            message = formatErrorMessage(e, language),
                            diagnostics = diagnostics,
                            diagnosticSummary = diagLine
                        )
                    )
                }
            } finally {
                isProcessingRecording.set(false)
            }
        }
    }

    private fun formatAudioApiFailureMessage(
        category: AudioFailureCategory,
        language: AppLanguage
    ): String = if (language == AppLanguage.BAMBARA) {
        when (category) {
            AudioFailureCategory.QUOTA ->
                "API hakɛ dafara (429 / Quota). Waati dɔɔnin kɔfɛ aw k'a ci kokura wala sɛbɛnni kɛ."
            AudioFailureCategory.APP_CHECK ->
                "App Check sira tɛ yen (403). Kuma ma ci Gemini ma — fili ye sécurité/config ye."
            AudioFailureCategory.AUTH ->
                "Firebase sira ma sɔrɔ (401). Aw ye app kokura da wala sɛbɛnni kɛ."
            AudioFailureCategory.INVALID_REQUEST ->
                "Audio wala modɛli ma sɔn (400 / Format). Aw ye sɛbɛnni kɛ."
            AudioFailureCategory.TIMEOUT ->
                "Waati tɛmɛna (Timeout). Aw ka rezɔ lajɛ, aw k'a ci kokura wala sɛbɛnni kɛ."
            AudioFailureCategory.SERVER_UNAVAILABLE ->
                "Gemini serveur tɛ yen sisan (503). Waati dɔɔnin kɔfɛ aw k'a ci kokura."
            AudioFailureCategory.PARSE_ERROR ->
                "Gemini jaabi sɛbɛncogo ma ɲɛ (JSON fili). Aw k'a ci kokura wala sɛbɛnni kɛ."
            AudioFailureCategory.NETWORK ->
                "Rezɔ tɛ yen. Aw ka internet lajɛ, aw k'a ci kokura wala sɛbɛnni kɛ."
            AudioFailureCategory.EMPTY_RESPONSE ->
                "Serveur jaabi gansan bɔra. Aw k'a ci kokura wala sɛbɛnni kɛ."
            AudioFailureCategory.UNKNOWN ->
                "Serveur fili kɛra (kumakan ma faamu tɛ). Aw k'a ci kokura wala sɛbɛnni kɛ."
        }
    } else {
        when (category) {
            AudioFailureCategory.QUOTA ->
                "Quota / limite de débit API atteint (429). Réessayez dans un instant ou écrivez en texte."
            AudioFailureCategory.APP_CHECK ->
                "Erreur Firebase App Check (403). L'appel Gemini est bloqué — ce n'est pas un problème de bambara."
            AudioFailureCategory.AUTH ->
                "Erreur d'authentification backend (401). Relancez l'application ou écrivez en texte."
            AudioFailureCategory.INVALID_REQUEST ->
                "Requête audio ou modèle refusé (400). Vérifiez le format audio ou écrivez en texte."
            AudioFailureCategory.TIMEOUT ->
                "Délai dépassé (Timeout). Vérifiez votre connexion, renvoyez l'audio ou écrivez."
            AudioFailureCategory.SERVER_UNAVAILABLE ->
                "Serveur Gemini temporairement indisponible (503). Renvoyez l'audio dans un moment."
            AudioFailureCategory.PARSE_ERROR ->
                "Réponse JSON invalide reçue de Gemini. Renvoyez l'audio ou écrivez en texte."
            AudioFailureCategory.NETWORK ->
                "Erreur réseau. Vérifiez Internet, renvoyez l'audio ou écrivez en texte."
            AudioFailureCategory.EMPTY_RESPONSE ->
                "Réponse vide renvoyée par le modèle Gemini. Renvoyez l'audio ou écrivez."
            AudioFailureCategory.UNKNOWN ->
                "Erreur technique backend (non liée à la langue). Renvoyez l'audio ou écrivez."
        }
    }

    fun updateDraftTranscript(newText: String) {
        _uiState.update { state ->
            val draft = state.voiceDraft
            if (draft is VoiceDraftState.ReadyForReview) {
                state.copy(voiceDraft = draft.copy(transcript = newText))
            } else state
        }
    }

    fun togglePlayDraftAudio() {
        val draftFile = when (val d = _uiState.value.voiceDraft) {
            is VoiceDraftState.Transcribing -> d.audioFile
            is VoiceDraftState.ReadyForReview -> d.audioFile
            is VoiceDraftState.FailedToUnderstand -> d.audioFile
            VoiceDraftState.None -> null
        } ?: return
        speaker.stop()
        draftPlayer.togglePlay(draftFile) {
            val lang = _uiState.value.language
            _uiState.update {
                it.copy(
                    userNotice = if (lang == AppLanguage.BAMBARA) {
                        "Kumakan ma se ka da lamɛnni la."
                    } else {
                        "Impossible de lire cet enregistrement."
                    }
                )
            }
        }
    }

    fun confirmAndSendVoiceDraft() {
        val draft = _uiState.value.voiceDraft
        if (draft !is VoiceDraftState.ReadyForReview) return
        val reviewedText = draft.transcript.trim()
        if (reviewedText.isEmpty()) return

        // Clear draft first so tapping twice cannot send duplicate user messages.
        clearVoiceDraftAndDeleteFile()
        sendTextMessage(overrideText = reviewedText, fromVoiceInput = true)
    }

    fun discardVoiceDraft() {
        clearVoiceDraftAndDeleteFile()
        _uiState.update { it.copy(voiceStatusBanner = null) }
    }

    private fun clearVoiceDraftAndDeleteFile() {
        draftPlayer.stop()
        val existingFile = when (val d = _uiState.value.voiceDraft) {
            is VoiceDraftState.Transcribing -> d.audioFile
            is VoiceDraftState.ReadyForReview -> d.audioFile
            is VoiceDraftState.FailedToUnderstand -> d.audioFile
            VoiceDraftState.None -> null
        }
        existingFile?.delete()
        _uiState.update { it.copy(voiceDraft = VoiceDraftState.None) }
    }

    fun toggleSpeakMessage(message: MessageEntity) {
        draftPlayer.stop()
        val lang = AppLanguage.fromCode(message.languageCode)
        speaker.speak(message.id, message.content, lang)
    }

    fun stopSpeaking() {
        speaker.stop()
    }

    fun retryLastPrompt() {
        val prompt = lastRetryPrompt
        if (!prompt.isNullOrBlank()) {
            _uiState.update { it.copy(generationState = AiGenerationState.Idle) }
            sendTextMessage(prompt)
        } else {
            _uiState.update { it.copy(generationState = AiGenerationState.Idle) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(generationState = AiGenerationState.Idle) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(userNotice = null) }
    }

    fun dismissVoiceHint() {
        speaker.clearHint()
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(userNotice = message) }
    }

    private suspend fun ensureConversation(initialTitle: String, language: AppLanguage): String {
        val existingId = activeConvIdFlow.value
        if (existingId != null) return existingId
        val created = repository.createConversation(
            title = initialTitle.trim().take(52),
            language = language
        )
        activeConvIdFlow.value = created.id
        _uiState.update { it.copy(activeConversationId = created.id) }
        return created.id
    }

    private fun formatErrorMessage(e: Exception, language: AppLanguage): String {
        val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
        return if (language == AppLanguage.BAMBARA) {
            if (detail != null) "Fili kɛra : $detail" else "Kuma ma se ka ci. Aw ka rezɔ lajɛ."
        } else {
            if (detail != null) "Erreur : $detail" else "Impossible de contacter IKA IA. Vérifiez votre connexion."
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.stopAndDiscard()
        draftPlayer.stop()
        speaker.shutdown()
    }
}
