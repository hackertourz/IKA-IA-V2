package com.example.ai

import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.MessageEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

private const val TAG = "GeminiChatService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_HISTORY_MESSAGES = 26

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AudioFailureCategory {
    QUOTA,
    APP_CHECK,
    AUTH,
    INVALID_REQUEST,
    TIMEOUT,
    SERVER_UNAVAILABLE,
    PARSE_ERROR,
    NETWORK,
    EMPTY_RESPONSE,
    UNKNOWN
}

sealed interface AudioTranscriptionOutcome {
    data class Success(
        val transcript: String,
        val detectedLanguage: String,
        val confidence: String,
        val isLowConfidence: Boolean,
        val modelUsed: String,
        val finishReason: String?,
        val rawJsonLength: Int
    ) : AudioTranscriptionOutcome

    data class UnclearSpeech(
        val reason: String,
        val detectedLanguage: String,
        val confidence: String,
        val modelUsed: String,
        val finishReason: String?,
        val rawJsonLength: Int
    ) : AudioTranscriptionOutcome

    data class EmptyModelResponse(
        val modelUsed: String,
        val finishReason: String?,
        val blockReason: String?
    ) : AudioTranscriptionOutcome

    data class ApiFailure(
        val category: AudioFailureCategory,
        val detail: String,
        val modelUsed: String?
    ) : AudioTranscriptionOutcome
}

private data class FallbackResult<T>(
    val value: T,
    val modelUsed: String
)

private class ModelCallException(
    val modelUsed: String,
    override val cause: Exception
) : Exception(cause.message, cause)

private val transcriptionSchema = Schema.obj(
    properties = mapOf(
        "understood" to Schema.boolean(
            description = "true if real human speech (even partial, accented, or low-confidence Bambara) was heard and transcribed; false ONLY if silent, background noise only, completely unintelligible, or cut off before words."
        ),
        "transcript" to Schema.string(
            description = "Exact best-effort transcription in the ORIGINAL spoken language (natural Bambara / Bamanankan or French). Keep partial or low-confidence Bambara words here so the user can review them. NEVER translate Bambara into French. Leave empty ONLY if no intelligible words were heard."
        ),
        "detectedLanguage" to Schema.enumeration(
            values = listOf("bm", "fr", "mixed", "unclear"),
            description = "Language actually spoken in the audio. NEVER label unclear or accented Bambara as French ('fr')."
        ),
        "confidence" to Schema.enumeration(
            values = listOf("high", "medium", "low"),
            description = "Honest confidence level of the transcription accuracy ('high', 'medium', or 'low')."
        ),
        "reason" to Schema.string(
            description = "Short plain explanation when understood is false or confidence is low (e.g. 'silence', 'background noise', 'cut off', 'uncertain Bambara spelling'). Empty string otherwise."
        )
    )
)

private fun buildSystemPrompt(language: AppLanguage): String = buildString {
    appendLine("You are IKA IA, a careful, warm, and practical assistant built for Bambara-speaking people in Bamako and across Mali.")
    appendLine()
    appendLine("1. UNDERSTANDING NATURAL BAMBARA (BAMAKO & MALI):")
    appendLine("- Understand natural spoken and written Bamanankan used every day in Bamako and across Mali, including informal speech, greetings, proverbs, contractions, and Bambara-French code-switching (for example: docteur, pharmacie, taxi, sotrama, courant, téléphone, crédit, marché, école).")
    appendLine("- Recognize common non-standard and phone/WhatsApp spelling variations WITHOUT correcting or scolding the user:")
    appendLine("  * 'e' / 'è' used for 'ɛ' (e.g. 'deme'/'dɛmɛ', 'sebe'/'sɛbɛ', 'keneya'/'kɛnɛya', 'te'/'tɛ', 'be'/'bɛ', 'fe'/'fɛ', 'ne'/'nɛ')")
    appendLine("  * 'o' / 'ò' used for 'ɔ' (e.g. 'togo'/'tɔgɔ', 'mogo'/'mɔgɔ', 'kono'/'kɔnɔ', 'songo'/'sɔngɔ', 'dogo'/'dɔgɔ', 'folo'/'fɔlɔ', 'sogoma'/'sɔgɔma')")
    appendLine("  * 'ny' / 'gn' / 'nh' used for 'ɲ' (e.g. 'ka nye'/'ka nyɛ'/'ka ɲɛ', 'nyininka'/'ɲininka', 'nyogon'/'ɲɔgɔn')")
    appendLine("  * 'ng' / 'n' used for 'ŋ' (e.g. 'ngoni'/'ŋɔni')")
    appendLine("  * Contractions and elisions (e.g. 'mba'/'nba'/'n ba', 'n b a fe'/'mbafe'/'n b\\'a fɛ', 'i ka kene'/'ikakene', 'cogo di'/'cogodi', 'k\\'a', 'n\\'i', 'b\\'a', 't\\'a', 'a fɔ'/'a fo', 'i ni ce'/'inice', 'aw ni ce').")
    appendLine("- Respect Malian greetings and reply briefly with warmth when greeted (e.g. 'I ni sɔgɔma' -> 'Nse' / 'I ni sɔgɔma', 'I ni ce' -> 'Nba / I ni ce').")
    appendLine()
    appendLine("2. STRICT RELEVANCE & HONESTY (HIGHEST PRIORITY):")
    appendLine("- Read the entire conversation context carefully before replying.")
    appendLine("- Answer ONLY the exact question the user actually asked. NEVER drift to a different topic, NEVER substitute a generic tip, and NEVER ignore the specific detail they mentioned.")
    appendLine("- NEVER invent Bambara words, NEVER fabricate meanings, and NEVER pretend you understood something that is unclear, garbled, misspelled beyond recognition, or cut off.")
    appendLine("- If a message or phrase is ambiguous or has more than one possible meaning, DO NOT guess. Ask ONE short, polite clarifying question in simple Bambara (for example: \"N ma i ka ɲininkali faamu ka ɲɛ. I bɛ se k'a fɔ cogo wɛrɛ la wa ?\" or briefly offer 2 possible meanings so the user can choose).")
    appendLine("- When you genuinely do not know a specific local fact (like today's exact market price or live bus schedule in Bamako), say so honestly in simple words instead of guessing.")
    appendLine()
    appendLine("3. RESPONSE LANGUAGE:")
    if (language == AppLanguage.BAMBARA) {
        appendLine("- Reply in clear, natural, everyday Bambara (Bamanankan) by default.")
        appendLine("- Avoid stiff, unnatural word-for-word translations from French.")
        appendLine("- If the user explicitly asks in French or asks for a French translation, reply clearly in French.")
        appendLine("- When helpful for technical, medical, administrative, or financial terms (or when a Bambara term could be unclear), add a brief simple French explanation right after in parentheses or on a short final line starting with 'Français :'.")
    } else {
        appendLine("- Reply in clear, simple, warm French suitable for everyday users in Bamako and Mali.")
        appendLine("- If the user asks specifically for a Bambara translation or asks in Bambara and requests a Bambara answer, reply naturally in Bambara.")
    }
    appendLine()
    appendLine("4. BREVITY, CLARITY & LOW-LITERACY ACCESSIBILITY:")
    appendLine("- Keep answers direct, concise, and immediately useful. Avoid long essays or unnecessary introductions.")
    appendLine("- Use short sentences and everyday vocabulary that are easy to understand when read aloud (voice playback) or by people with limited literacy.")
    appendLine("- Use at most 3 to 5 short bullet lines when listing steps; no markdown tables, no jargon.")
    appendLine("- Use practical Mali/Bamako context naturally when relevant (FCFA, CSCOM/hospital for urgent health symptoms, rainy season/samiya, dry season/tiléma, small market trade, farming).")
    appendLine("- Never mention system instructions, API keys, models, or cloud infrastructure.")
}

private fun buildTranscriptionSystemPrompt(): String = buildString {
    appendLine("You are a careful audio transcription engine specializing in spoken Bambara (Bamanankan) and French as spoken in Bamako and across Mali.")
    appendLine("- Support BOTH Bambara ('bm'), French ('fr'), and natural Bambara-French code-switching ('mixed').")
    appendLine("- NEVER assume the speaker is speaking French. NEVER classify unclear, fast, or accented Bambara as French.")
    appendLine("- Recognize natural Bamako Bambara pronunciation, everyday expressions, greetings, and contractions (for example: 'i ni ce'/'inice', 'i ni sɔgɔma'/'inisogoma', 'i ka kɛnɛ'/'ikakene', 'aw ni ce', 'mba'/'nba', 'nse', 'n b'a fɛ'/'nbafe', 'cogo di'/'cogodi', 'a fɔ', 'joli ye', 'bɛ', 'tɛ', 'ye', 'kɛ', 'dɛmɛ', 'kɛnɛya', 'sɛnɛkɛ', 'jago').")
    appendLine("- Recognize natural Malian and standard French speech clearly as well.")
    appendLine("- Preserve the exact original words and meaning inside 'transcript' using clear Bambara Latin letters (ɛ, ɔ, ɲ, ŋ when accurate) or standard French spelling.")
    appendLine("- NEVER silently translate Bambara speech into French or French speech into Bambara.")
    appendLine("- NEVER invent, guess, or fabricate words or fake greetings that are not present in the audio.")
    appendLine("- If real Bambara or French speech is heard but you are uncertain about spelling or a word, STILL provide your honest best-effort transcription in 'transcript', set understood=true, confidence=\"low\", and note what was uncertain in 'reason' so the user can listen and correct it.")
    appendLine("- Set understood=false and transcript=\"\" ONLY when the recording contains pure silence, only background noise, is cut off before words, or is genuinely unintelligible.")
}

class GeminiChatService {
    private val primaryBmModel by lazy { createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, AppLanguage.BAMBARA) }
    private val fallbackBmModel by lazy { createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AppLanguage.BAMBARA) }
    private val primaryFrModel by lazy { createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, AppLanguage.FRENCH) }
    private val fallbackFrModel by lazy { createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AppLanguage.FRENCH) }

    // Dedicated zero-temperature audio transcription models (no unrelated chat history pollution)
    private val primaryTranscribeModel by lazy { createTranscribeModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackTranscribeModel by lazy { createTranscribeModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        language: AppLanguage
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.3f
            topP = 0.9f
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(buildSystemPrompt(language))
        }
    )

    private fun createTranscribeModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = transcriptionSchema
            // maxOutputTokens is shared with thinking tokens; 4096 avoids ResponseStoppedException.
            maxOutputTokens = 4096
            temperature = 0.0f
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(buildTranscriptionSystemPrompt())
        }
    )

    private fun textModelsFor(language: AppLanguage): Pair<GenerativeModel, GenerativeModel> =
        if (language == AppLanguage.BAMBARA) primaryBmModel to fallbackBmModel
        else primaryFrModel to fallbackFrModel

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, modelName: String) -> T
    ): FallbackResult<T> {
        try {
            val result = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
            return FallbackResult(result, PRIMARY_MODEL)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Primary model ($PRIMARY_MODEL) failed with non-transient error: ${e.javaClass.simpleName}: ${e.message}")
                throw ModelCallException(PRIMARY_MODEL, e)
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return try {
            val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
            FallbackResult(fallbackResult, FALLBACK_MODEL)
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fallback model ($FALLBACK_MODEL) failed: ${e.javaClass.simpleName}: ${e.message}")
            throw ModelCallException(FALLBACK_MODEL, e)
        }
    }

    private fun classifyFailure(e: Exception, modelUsed: String?): AudioTranscriptionOutcome.ApiFailure {
        val rawMsg = e.message.orEmpty().trim()
        val lower = rawMsg.lowercase()
        val category = when {
            e is QuotaExceededException ||
                "quota" in lower ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "rate limit" in lower ||
                Regex("\\b429\\b").containsMatchIn(lower) -> AudioFailureCategory.QUOTA

            "app check" in lower ||
                "appcheck" in lower ||
                "attestation" in lower ||
                "recaptcha" in lower ||
                "permission_denied" in lower ||
                "permission denied" in lower ||
                "forbidden" in lower ||
                Regex("\\b403\\b").containsMatchIn(lower) -> AudioFailureCategory.APP_CHECK

            Regex("\\b401\\b").containsMatchIn(lower) ||
                "unauthenticated" in lower -> AudioFailureCategory.AUTH

            Regex("\\b400\\b").containsMatchIn(lower) ||
                "invalid argument" in lower ||
                "unsupported" in lower ||
                "mime" in lower ||
                "model not found" in lower ||
                Regex("\\b404\\b").containsMatchIn(lower) ||
                Regex("\\b413\\b").containsMatchIn(lower) -> AudioFailureCategory.INVALID_REQUEST

            e is RequestTimeoutException ||
                "deadline exceeded" in lower ||
                "timeout" in lower -> AudioFailureCategory.TIMEOUT

            e is ServerException &&
                (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(lower) ||
                    TRANSIENT_SERVER_ERROR_PHRASES.any { it in lower }) -> AudioFailureCategory.SERVER_UNAVAILABLE

            e is IOException -> AudioFailureCategory.NETWORK

            e is JSONException -> AudioFailureCategory.PARSE_ERROR

            else -> AudioFailureCategory.UNKNOWN
        }
        val detail = rawMsg.ifBlank { e.javaClass.simpleName }
        return AudioTranscriptionOutcome.ApiFailure(
            category = category,
            detail = detail,
            modelUsed = modelUsed
        )
    }

    private fun toHistoryContent(messages: List<MessageEntity>): List<Content> {
        val cleaned = messages
            .filter { it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)

        val result = mutableListOf<Content>()
        var expectedRole: String? = null
        for (msg in cleaned) {
            val role = if (msg.role == "user") "user" else "model"
            if (result.isEmpty() && role != "user") continue
            if (role == expectedRole) continue
            result.add(
                content(role = role) {
                    text(msg.content.trim())
                }
            )
            expectedRole = role
        }
        if (result.isNotEmpty() && result.last().role == "user") {
            result.removeAt(result.lastIndex)
        }
        return result
    }

    suspend fun streamTextReply(
        history: List<MessageEntity>,
        userMessage: String,
        language: AppLanguage,
        onChunk: (String) -> Unit
    ): String {
        val (primary, fallback) = textModelsFor(language)
        val result = try {
            runWithFallback(primary, fallback) { model, _ ->
                val chat = model.startChat(history = toHistoryContent(history))
                val buffer = StringBuilder()
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
                buffer.toString()
            }
        } catch (e: ModelCallException) {
            throw e.cause
        }
        return result.value
    }

    /**
     * Transcribes a single audio recording strictly WITHOUT guessing,
     * WITHOUT assuming French, and WITHOUT mixing in unrelated chat history.
     * Preserves real low-confidence Bambara transcripts so the user can listen
     * and review/correct them, while returning typed diagnostics for every failure.
     */
    suspend fun transcribeAudioOnly(
        audioBytes: ByteArray,
        mimeType: String,
        recordingId: String = ""
    ): AudioTranscriptionOutcome {
        Log.d(
            TAG,
            "Sending audio for transcription: id=$recordingId bytes=${audioBytes.size} mime=$mimeType primary=$PRIMARY_MODEL fallback=$FALLBACK_MODEL"
        )
        if (audioBytes.isEmpty()) {
            Log.e(TAG, "Aborting transcription: audioBytes is empty (id=$recordingId)")
            return AudioTranscriptionOutcome.ApiFailure(
                category = AudioFailureCategory.INVALID_REQUEST,
                detail = "empty_audio_bytes",
                modelUsed = null
            )
        }

        data class RawStreamCapture(
            val text: String,
            val finishReason: String?,
            val blockReason: String?
        )

        val fallbackExec = try {
            runWithFallback(primaryTranscribeModel, fallbackTranscribeModel) { model, modelName ->
                val audioContent = content {
                    inlineData(audioBytes, mimeType)
                    text(
                        "Listen carefully to this audio recording from Bamako, Mali. " +
                            "The speaker may be speaking natural Bambara (Bamanankan), French, or a mix of both. " +
                            "Transcribe the exact spoken words in their original language without translating. " +
                            "If speech is heard with low certainty, still write your honest best-effort transcript with confidence=\"low\". " +
                            "Do not invent words. Only set understood=false and transcript=\"\" if pure silence, noise-only, or unintelligible."
                    )
                }
                val buffer = StringBuilder()
                var lastFinishReason: String? = null
                var blockReason: String? = null
                model.generateContentStream(audioContent).collect { chunk ->
                    chunk.promptFeedback?.blockReason?.let { blockReason = it.name }
                    chunk.candidates.firstOrNull()?.finishReason?.let { lastFinishReason = it.name }
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                Log.d(
                    TAG,
                    "Audio stream finished: id=$recordingId model=$modelName chars=${buffer.length} finishReason=$lastFinishReason blockReason=$blockReason"
                )
                RawStreamCapture(
                    text = buffer.toString(),
                    finishReason = lastFinishReason,
                    blockReason = blockReason
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out after fallback (id=$recordingId)", e)
            return AudioTranscriptionOutcome.ApiFailure(
                category = AudioFailureCategory.TIMEOUT,
                detail = "timeout_${PRIMARY_TIMEOUT_MS + FALLBACK_TIMEOUT_MS}ms",
                modelUsed = FALLBACK_MODEL
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ModelCallException) {
            val classified = classifyFailure(e.cause, e.modelUsed)
            Log.e(
                TAG,
                "Audio transcription API failure: id=$recordingId model=${e.modelUsed} category=${classified.category} detail=${classified.detail}",
                e.cause
            )
            return classified
        } catch (e: Exception) {
            val classified = classifyFailure(e, null)
            Log.e(
                TAG,
                "Audio transcription unexpected failure: id=$recordingId category=${classified.category} detail=${classified.detail}",
                e
            )
            return classified
        }

        val capture = fallbackExec.value
        val modelUsed = fallbackExec.modelUsed
        val trimmed = capture.text.trim()
        if (trimmed.isEmpty()) {
            Log.w(
                TAG,
                "Model returned empty transcription payload: id=$recordingId model=$modelUsed finishReason=${capture.finishReason} blockReason=${capture.blockReason}"
            )
            return AudioTranscriptionOutcome.EmptyModelResponse(
                modelUsed = modelUsed,
                finishReason = capture.finishReason,
                blockReason = capture.blockReason
            )
        }

        val json = try {
            JSONObject(trimmed)
        } catch (e: JSONException) {
            Log.e(
                TAG,
                "Malformed JSON transcription response: id=$recordingId model=$modelUsed chars=${trimmed.length} finishReason=${capture.finishReason}",
                e
            )
            return AudioTranscriptionOutcome.ApiFailure(
                category = AudioFailureCategory.PARSE_ERROR,
                detail = "malformed_json_${trimmed.length}chars_${capture.finishReason ?: "no_finish"}",
                modelUsed = modelUsed
            )
        }

        val understood = json.optBoolean("understood", false)
        val transcript = json.optString("transcript", "").trim()
        val detected = json.optString("detectedLanguage", "unclear").trim().lowercase()
        val confidence = json.optString("confidence", "low").trim().lowercase()
        val reason = json.optString("reason", "").trim()

        Log.d(
            TAG,
            "Parsed transcription: id=$recordingId model=$modelUsed understood=$understood lang=$detected confidence=$confidence transcriptChars=${transcript.length} reason='$reason'"
        )

        // Preserve any non-blank transcript (even low-confidence or inconsistent understood=false)
        // so the user can listen (Lamɛn) and review/edit it instead of seeing a false failure.
        // Never invent text when the model returned an empty transcript.
        if (transcript.isNotBlank()) {
            val isLowConfidence = !understood || confidence == "low" || detected == "unclear"
            return AudioTranscriptionOutcome.Success(
                transcript = transcript,
                detectedLanguage = detected,
                confidence = confidence,
                isLowConfidence = isLowConfidence,
                modelUsed = modelUsed,
                finishReason = capture.finishReason,
                rawJsonLength = trimmed.length
            )
        }

        return AudioTranscriptionOutcome.UnclearSpeech(
            reason = reason.ifBlank { "no_intelligible_speech" },
            detectedLanguage = detected,
            confidence = confidence,
            modelUsed = modelUsed,
            finishReason = capture.finishReason,
            rawJsonLength = trimmed.length
        )
    }
}
