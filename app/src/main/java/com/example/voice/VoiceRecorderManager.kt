package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "VoiceRecorderManager"
private const val MAX_RECORDING_MS = 60_000L
private const val MIN_RECORDING_MS = 500L
private const val MAX_INLINE_AUDIO_BYTES = 14_000_000 // Safe headroom for ~33% base64 inflation under 20 MB.
private const val AUDIO_MIME_WAV = "audio/wav"
private const val WAV_HEADER_SIZE = 44
private const val CHANNELS_MONO = 1
private const val BITS_PER_SAMPLE_16 = 16
private const val VOICE_FRAME_RMS_THRESHOLD = 280.0 // ~-41 dBFS noise gate for active voice frame detection.

private val CANDIDATE_SAMPLE_RATES = intArrayOf(16_000, 44_100, 48_000, 8_000)

private data class AudioSourceOption(val id: Int, val label: String)

private val CANDIDATE_AUDIO_SOURCES = listOf(
    AudioSourceOption(MediaRecorder.AudioSource.MIC, "MIC"),
    AudioSourceOption(MediaRecorder.AudioSource.VOICE_RECOGNITION, "VOICE_RECOGNITION"),
    AudioSourceOption(MediaRecorder.AudioSource.DEFAULT, "DEFAULT")
)

data class AudioDiagnostics(
    val durationMs: Long,
    val byteCount: Int,
    val mimeType: String,
    val sampleRateHz: Int = 16_000,
    val audioSource: String = "MIC",
    val peakAmplitude: Int,
    val rmsDb: Double = -96.0,
    val activeFrameRatio: Float = 0f,
    val totalSamples: Long = 0L,
    val hasValidHeader: Boolean,
    val isMicMuted: Boolean = false,
    val isClientSilenced: Boolean = false
) {
    /** True when the captured PCM waveform genuinely contains audible voice-level energy. */
    val hasRealVoiceSignal: Boolean
        get() = !isMicMuted &&
            !isClientSilenced &&
            totalSamples > 0L &&
            peakAmplitude >= 600 &&
            rmsDb >= -44.0 &&
            activeFrameRatio >= 0.03f

    /** True ONLY when the real PCM stream is genuinely near-digital silence (no mic signal). */
    val looksSilent: Boolean
        get() = totalSamples >= 2_000L && peakAmplitude < 120 && rmsDb < -56.0

    fun toSummary(modelUsed: String? = null): String {
        val kb = (byteCount / 1024.0).coerceAtLeast(0.1)
        val sec = durationMs / 1000.0
        val headerTag = if (hasValidHeader) "wav:ok" else "wav:bad"
        val voicePct = (activeFrameRatio * 100f).toInt().coerceIn(0, 100)
        val muteTag = when {
            isClientSilenced -> " · MIC_SILENCED_BY_OS"
            isMicMuted -> " · MIC_MUTED"
            else -> ""
        }
        val modelPart = if (!modelUsed.isNullOrBlank()) " · $modelUsed" else ""
        return "%.1f KB · %.1fs · %dHz %s · %s · peak:%d · %.0fdB · voice:%d%%%s%s".format(
            kb,
            sec,
            sampleRateHz,
            audioSource,
            headerTag,
            peakAmplitude,
            rmsDb,
            voicePct,
            muteTag,
            modelPart
        )
    }
}

internal data class PcmChunkStats(
    val peak: Int,
    val sumSquares: Double,
    val rms: Double
)

internal fun analyzePcmChunk(samples: ShortArray, count: Int): PcmChunkStats {
    if (count <= 0) return PcmChunkStats(0, 0.0, 0.0)
    var peak = 0
    var sumSquares = 0.0
    for (i in 0 until count) {
        val s = samples[i].toInt()
        val a = abs(s)
        if (a > peak) peak = a
        val d = s.toDouble()
        sumSquares += d * d
    }
    val rms = sqrt(sumSquares / count.toDouble())
    return PcmChunkStats(peak = peak, sumSquares = sumSquares, rms = rms)
}

internal fun computeRmsDb(sumSquares: Double, sampleCount: Long): Double {
    if (sampleCount <= 0L || sumSquares <= 0.0) return -96.0
    val rms = sqrt(sumSquares / sampleCount.toDouble())
    if (rms <= 0.5) return -96.0
    val ratio = (rms / 32767.0).coerceIn(1e-6, 1.0)
    return (20.0 * log10(ratio)).coerceIn(-96.0, 0.0)
}

internal fun buildWavHeader(
    pcmByteCount: Int,
    sampleRateHz: Int,
    channels: Int = CHANNELS_MONO,
    bitsPerSample: Int = BITS_PER_SAMPLE_16
): ByteArray {
    val byteRate = sampleRateHz * channels * (bitsPerSample / 8)
    val blockAlign = (channels * (bitsPerSample / 8)).toShort()
    val buffer = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
    buffer.putInt(36 + pcmByteCount)
    buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
    buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
    buffer.putInt(16) // PCM subchunk size
    buffer.putShort(1) // PCM audio format
    buffer.putShort(channels.toShort())
    buffer.putInt(sampleRateHz)
    buffer.putInt(byteRate)
    buffer.putShort(blockAlign)
    buffer.putShort(bitsPerSample.toShort())
    buffer.put("data".toByteArray(Charsets.US_ASCII))
    buffer.putInt(pcmByteCount)
    return buffer.array()
}

internal fun hasWavHeader(bytes: ByteArray): Boolean {
    if (bytes.size < WAV_HEADER_SIZE) return false
    return bytes[0] == 'R'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() &&
        bytes[9] == 'A'.code.toByte() &&
        bytes[10] == 'V'.code.toByte() &&
        bytes[11] == 'E'.code.toByte()
}

sealed interface RecordedAudioResult {
    data class Success(
        val recordingId: String,
        val file: File,
        val bytes: ByteArray,
        val mimeType: String,
        val durationMs: Long,
        val diagnostics: AudioDiagnostics
    ) : RecordedAudioResult

    data object AlreadyStopped : RecordedAudioResult
    data class TooShort(val durationMs: Long) : RecordedAudioResult
    data class TooLarge(val byteCount: Long) : RecordedAudioResult
    data class InvalidContainer(val diagnostics: AudioDiagnostics) : RecordedAudioResult
    data class EmptyOrFailed(val detail: String) : RecordedAudioResult
}

sealed interface RecorderStartError {
    data object AlreadyRecording : RecorderStartError
    data object PermissionDenied : RecorderStartError
    data object UnsupportedFormat : RecorderStartError
    data object Unavailable : RecorderStartError
}

/**
 * Direct Android [AudioRecord] PCM-to-WAV microphone recorder.
 *
 * Does NOT use browser or Android SpeechRecognition APIs, which fail on Bambara.
 * Captures real 16-bit mono PCM samples, measures true peak/RMS/active-voice metrics,
 * verifies the RIFF/WAVE header, and delivers standard `audio/wav` bytes for Gemini.
 */
class VoiceRecorderManager(private val context: Context) {
    private val lock = Any()
    private val isCapturing = AtomicBoolean(false)

    private var activeRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var currentFile: File? = null
    private var currentRecordingId: String? = null
    private var currentSampleRate = 16_000
    private var currentSourceLabel = "MIC"
    private var currentMicMuted = false
    private var startTimeMs = 0L
    private var activeSessionFinalized = false

    @Volatile
    private var peakAmplitude = 0
    @Volatile
    private var totalSumSquares = 0.0
    @Volatile
    private var totalSamples = 0L
    @Volatile
    private var totalChunks = 0
    @Volatile
    private var activeChunks = 0
    @Volatile
    private var lastReadErrorCode: Int? = null
    @Volatile
    private var captureExceptionDetail: String? = null
    @Volatile
    private var clientSilencedByOs = false

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    fun start(
        scope: CoroutineScope,
        onMaxDurationReached: (recordingId: String) -> Unit
    ): RecorderStartError? {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            Log.e(TAG, "RECORD_AUDIO permission not granted when starting AudioRecord")
            return RecorderStartError.PermissionDenied
        }

        synchronized(lock) {
            if (_isRecording.value && activeRecord != null) {
                Log.w(TAG, "Ignored duplicate start() while already recording")
                return RecorderStartError.AlreadyRecording
            }
            cleanupResourcesLocked()

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val micMuted = audioManager?.isMicrophoneMute ?: false
            val audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
            if (micMuted) {
                Log.w(TAG, "System microphone mute flag is ON (AudioManager.isMicrophoneMute=true)")
            }

            val initialized = tryCreateAudioRecord()
                ?: return RecorderStartError.UnsupportedFormat

            val (audioRecord, sampleRate, sourceLabel, minBufferBytes) = initialized
            val recordingId = UUID.randomUUID().toString()
            val cacheFile = File(context.cacheDir, "ika_voice_$recordingId.wav")

            return try {
                audioRecord.startRecording()
                if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    Log.e(TAG, "AudioRecord failed to enter RECORDSTATE_RECORDING (state=${audioRecord.recordingState}, mode=$audioMode)")
                    audioRecord.release()
                    cacheFile.delete()
                    return RecorderStartError.Unavailable
                }

                activeRecord = audioRecord
                currentFile = cacheFile
                currentRecordingId = recordingId
                currentSampleRate = sampleRate
                currentSourceLabel = sourceLabel
                currentMicMuted = micMuted
                activeSessionFinalized = false
                startTimeMs = System.currentTimeMillis()
                peakAmplitude = 0
                totalSumSquares = 0.0
                totalSamples = 0L
                totalChunks = 0
                activeChunks = 0
                lastReadErrorCode = null
                captureExceptionDetail = null
                clientSilencedByOs = false
                isCapturing.set(true)
                _isRecording.value = true
                _elapsedMs.value = 0L
                _amplitude.value = 0.08f

                Log.d(
                    TAG,
                    "AudioRecord started: id=$recordingId source=$sourceLabel sampleRate=${sampleRate}Hz minBuf=$minBufferBytes micMuted=$micMuted audioMode=$audioMode"
                )

                captureJob = scope.launch(Dispatchers.IO) {
                    recordPcmToWav(
                        scope = scope,
                        record = audioRecord,
                        outputFile = cacheFile,
                        sampleRateHz = sampleRate,
                        recordingId = recordingId,
                        onMaxDurationReached = onMaxDurationReached
                    )
                }
                null
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException starting AudioRecord", e)
                runCatching { audioRecord.release() }
                cacheFile.delete()
                RecorderStartError.PermissionDenied
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start AudioRecord", e)
                runCatching { audioRecord.release() }
                cacheFile.delete()
                RecorderStartError.Unavailable
            }
        }
    }

    private data class InitializedAudioRecord(
        val record: AudioRecord,
        val sampleRateHz: Int,
        val sourceLabel: String,
        val minBufferBytes: Int
    )

    @SuppressLint("MissingPermission")
    private fun tryCreateAudioRecord(): InitializedAudioRecord? {
        for (source in CANDIDATE_AUDIO_SOURCES) {
            for (rate in CANDIDATE_SAMPLE_RATES) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufferBytes = (minBuf * 2).coerceAtLeast(rate * 2 / 5) // >=200ms buffer
                val candidate = try {
                    AudioRecord(
                        source.id,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferBytes
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "AudioRecord init threw for source=${source.label} rate=$rate: ${e.message}")
                    null
                }
                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    return InitializedAudioRecord(candidate, rate, source.label, bufferBytes)
                } else {
                    runCatching { candidate?.release() }
                }
            }
        }
        Log.e(TAG, "No supported AudioRecord configuration found across candidate sources/rates")
        return null
    }

    private fun recordPcmToWav(
        scope: CoroutineScope,
        record: AudioRecord,
        outputFile: File,
        sampleRateHz: Int,
        recordingId: String,
        onMaxDurationReached: (String) -> Unit
    ) {
        val chunkSamples = (sampleRateHz / 50).coerceAtLeast(320) // ~20ms frame
        val shortBuffer = ShortArray(chunkSamples)
        val byteBuffer = ByteBuffer.allocate(chunkSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        var pcmBytesWritten = 0
        var maxDurationTriggered = false
        var lastUiUpdateMs = 0L

        try {
            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                // Reserve 44 bytes for RIFF/WAVE header (patched cleanly after loop ends).
                out.write(buildWavHeader(0, sampleRateHz))

                while (isCapturing.get()) {
                    val readCount = record.read(shortBuffer, 0, shortBuffer.size)
                    if (readCount > 0) {
                        val stats = analyzePcmChunk(shortBuffer, readCount)
                        if (stats.peak > peakAmplitude) {
                            peakAmplitude = stats.peak
                        }
                        totalSumSquares += stats.sumSquares
                        totalSamples += readCount.toLong()
                        totalChunks++
                        if (stats.rms >= VOICE_FRAME_RMS_THRESHOLD) {
                            activeChunks++
                        }

                        byteBuffer.clear()
                        for (i in 0 until readCount) {
                            byteBuffer.putShort(shortBuffer[i])
                        }
                        val bytesThisChunk = readCount * 2
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !clientSilencedByOs) {
                            val silenced = runCatching {
                                record.activeRecordingConfiguration?.isClientSilenced == true
                            }.getOrDefault(false)
                            if (silenced) {
                                clientSilencedByOs = true
                                Log.w(TAG, "AudioRecord client silenced by OS (another app may hold mic): id=$recordingId")
                            }
                        }
                        if (pcmBytesWritten + bytesThisChunk + WAV_HEADER_SIZE > MAX_INLINE_AUDIO_BYTES) {
                            maxDurationTriggered = true
                            scope.launch(Dispatchers.Main) {
                                onMaxDurationReached(recordingId)
                            }
                            break
                        }
                        out.write(byteBuffer.array(), 0, bytesThisChunk)
                        pcmBytesWritten += bytesThisChunk

                        val now = System.currentTimeMillis()
                        val elapsed = now - startTimeMs
                        if (now - lastUiUpdateMs >= 65L) {
                            lastUiUpdateMs = now
                            _elapsedMs.value = elapsed
                            // Smooth responsive waveform level driven by real PCM RMS/peak energy.
                            val normalized = min(1f, (stats.rms.toFloat() / 6500f).coerceAtLeast(0.08f))
                            _amplitude.value = normalized
                        }
                        if (elapsed >= MAX_RECORDING_MS && !maxDurationTriggered) {
                            maxDurationTriggered = true
                            scope.launch(Dispatchers.Main) {
                                onMaxDurationReached(recordingId)
                            }
                            break
                        }
                    } else if (readCount < 0) {
                        lastReadErrorCode = readCount
                        Log.e(TAG, "AudioRecord.read error code=$readCount (id=$recordingId)")
                        break
                    }
                }
                out.flush()
            }

            if (outputFile.exists() && outputFile.length() >= WAV_HEADER_SIZE) {
                val finalHeader = buildWavHeader(pcmBytesWritten, sampleRateHz)
                RandomAccessFile(outputFile, "rw").use { raf ->
                    raf.seek(0L)
                    raf.write(finalHeader)
                }
            }
            Log.d(
                TAG,
                "PCM capture loop finished: id=$recordingId pcmBytes=$pcmBytesWritten totalSamples=$totalSamples peak=$peakAmplitude chunks=$totalChunks activeChunks=$activeChunks readErr=$lastReadErrorCode"
            )
        } catch (e: Exception) {
            captureExceptionDetail = e.javaClass.simpleName
            Log.e(TAG, "Error during PCM capture to WAV (id=$recordingId)", e)
        }
    }

    /**
     * Thread-safe single-finalization suspend stop.
     * Flushes the IO capture thread and patches the WAV header before reading file bytes,
     * never blocking the UI thread. Calling stop twice safely returns [RecordedAudioResult.AlreadyStopped].
     */
    suspend fun stopAndKeepAudio(expectedRecordingId: String? = null): RecordedAudioResult {
        val jobToJoin: Job?
        val recordToStop: AudioRecord?
        val file: File?
        val recordingId: String
        val sampleRate: Int
        val sourceLabel: String
        val micMuted: Boolean
        val durationMs: Long

        synchronized(lock) {
            if (activeSessionFinalized || activeRecord == null) {
                Log.w(TAG, "Ignored duplicate stopAndKeepAudio() (already finalized)")
                return RecordedAudioResult.AlreadyStopped
            }
            val currentId = currentRecordingId ?: return RecordedAudioResult.AlreadyStopped
            if (expectedRecordingId != null && expectedRecordingId != currentId) {
                Log.w(TAG, "Ignored mismatched stopAndKeepAudio(): expected=$expectedRecordingId actual=$currentId")
                return RecordedAudioResult.AlreadyStopped
            }
            activeSessionFinalized = true
            isCapturing.set(false)
            recordingId = currentId
            jobToJoin = captureJob
            recordToStop = activeRecord
            file = currentFile
            sampleRate = currentSampleRate
            sourceLabel = currentSourceLabel
            micMuted = currentMicMuted
            durationMs = if (startTimeMs > 0L) System.currentTimeMillis() - startTimeMs else 0L

            captureJob = null
            activeRecord = null
            currentFile = null
            currentRecordingId = null
            _isRecording.value = false
            _amplitude.value = 0f
            _elapsedMs.value = 0L
        }

        return withContext(Dispatchers.IO) {
            try {
                runCatching {
                    if (recordToStop?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recordToStop.stop()
                    }
                }
                jobToJoin?.join()
            } finally {
                runCatching { recordToStop?.release() }
            }

            val capturedException = captureExceptionDetail
            val readErr = lastReadErrorCode
            if (capturedException != null) {
                file?.delete()
                return@withContext RecordedAudioResult.EmptyOrFailed("capture_exception_$capturedException")
            }
            if (readErr != null && totalSamples == 0L) {
                file?.delete()
                return@withContext RecordedAudioResult.EmptyOrFailed("audio_record_error_$readErr")
            }

            val pcmDurationMs = if (sampleRate > 0 && totalSamples > 0L) {
                (totalSamples * 1000L) / sampleRate
            } else {
                durationMs
            }

            if (pcmDurationMs < MIN_RECORDING_MS) {
                Log.w(TAG, "Recording too short: id=$recordingId durationMs=$pcmDurationMs")
                file?.delete()
                return@withContext RecordedAudioResult.TooShort(pcmDurationMs)
            }
            if (file == null || !file.exists()) {
                Log.e(TAG, "WAV file missing after capture: id=$recordingId")
                return@withContext RecordedAudioResult.EmptyOrFailed("missing_wav_file")
            }
            val fileLength = file.length()
            if (fileLength <= WAV_HEADER_SIZE) {
                Log.e(TAG, "WAV file contains header only: id=$recordingId bytes=$fileLength")
                file.delete()
                return@withContext RecordedAudioResult.EmptyOrFailed("empty_pcm_payload_${fileLength}B")
            }
            if (fileLength > MAX_INLINE_AUDIO_BYTES) {
                Log.e(TAG, "WAV file exceeds safe inline cap: id=$recordingId bytes=$fileLength")
                file.delete()
                return@withContext RecordedAudioResult.TooLarge(fileLength)
            }

            val bytes = file.readBytes()
            if (bytes.size.toLong() != fileLength) {
                Log.e(TAG, "Incomplete WAV read: id=$recordingId expected=$fileLength actual=${bytes.size}")
                file.delete()
                return@withContext RecordedAudioResult.EmptyOrFailed("incomplete_read_${bytes.size}_of_${fileLength}")
            }

            val hasHeader = hasWavHeader(bytes)
            val rmsDb = computeRmsDb(totalSumSquares, totalSamples)
            val activeRatio = if (totalChunks > 0) activeChunks.toFloat() / totalChunks.toFloat() else 0f
            val diagnostics = AudioDiagnostics(
                durationMs = pcmDurationMs,
                byteCount = bytes.size,
                mimeType = AUDIO_MIME_WAV,
                sampleRateHz = sampleRate,
                audioSource = sourceLabel,
                peakAmplitude = peakAmplitude,
                rmsDb = rmsDb,
                activeFrameRatio = activeRatio,
                totalSamples = totalSamples,
                hasValidHeader = hasHeader,
                isMicMuted = micMuted,
                isClientSilenced = clientSilencedByOs
            )

            Log.d(
                TAG,
                "WAV finalized: id=$recordingId ${diagnostics.toSummary()} hasVoice=${diagnostics.hasRealVoiceSignal} silent=${diagnostics.looksSilent}"
            )
            if (!hasHeader) {
                Log.e(TAG, "Invalid RIFF/WAVE header: id=$recordingId")
                file.delete()
                return@withContext RecordedAudioResult.InvalidContainer(diagnostics)
            }

            RecordedAudioResult.Success(
                recordingId = recordingId,
                file = file,
                bytes = bytes,
                mimeType = AUDIO_MIME_WAV,
                durationMs = pcmDurationMs,
                diagnostics = diagnostics
            )
        }
    }

    fun stopAndDiscard() {
        synchronized(lock) {
            isCapturing.set(false)
            activeSessionFinalized = true
            val oldFile = currentFile
            cleanupResourcesLocked()
            oldFile?.delete()
        }
    }

    private fun cleanupResourcesLocked() {
        isCapturing.set(false)
        captureJob?.cancel()
        captureJob = null
        try {
            activeRecord?.apply {
                if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    runCatching { stop() }
                }
                release()
            }
        } catch (_: Exception) {
        } finally {
            activeRecord = null
            currentFile = null
            currentRecordingId = null
            _isRecording.value = false
            _amplitude.value = 0f
            _elapsedMs.value = 0L
        }
    }
}

class RecordedAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun togglePlay(file: File, onError: () -> Unit) {
        if (_isPlaying.value) {
            stop()
            return
        }
        if (!file.exists() || file.length() <= WAV_HEADER_SIZE) {
            onError()
            return
        }
        stop()
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError()
                    true
                }
                prepare()
                start()
            }
            _isPlaying.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to play recorded voice clip", e)
            stop()
            onError()
        }
    }

    fun stop() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            _isPlaying.value = false
        }
    }
}
