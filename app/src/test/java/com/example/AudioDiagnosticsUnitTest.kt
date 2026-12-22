package com.example

import com.example.voice.AudioDiagnostics
import com.example.voice.analyzePcmChunk
import com.example.voice.buildWavHeader
import com.example.voice.computeRmsDb
import com.example.voice.hasWavHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioDiagnosticsUnitTest {

    @Test
    fun wavHeader_buildsValidRiffWavePcmHeader() {
        val pcmBytes = 32_000
        val header = buildWavHeader(pcmByteCount = pcmBytes, sampleRateHz = 16_000)

        assertEquals(44, header.size)
        assertTrue(hasWavHeader(header))

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcmBytes, bb.getInt(4)) // RIFF chunk size
        assertEquals(1.toShort(), bb.getShort(20)) // Audio format = PCM
        assertEquals(1.toShort(), bb.getShort(22)) // Mono
        assertEquals(16_000, bb.getInt(24)) // Sample rate
        assertEquals(32_000, bb.getInt(28)) // Byte rate = 16000 * 1 * 2
        assertEquals(pcmBytes, bb.getInt(40)) // Data chunk size
    }

    @Test
    fun hasWavHeader_rejectsCorruptOrTooShortBytes() {
        assertFalse(hasWavHeader(byteArrayOf()))
        assertFalse(hasWavHeader(ByteArray(20)))
        assertFalse(hasWavHeader("0123456789012345678901234567890123456789012345".toByteArray()))
    }

    @Test
    fun pcmAnalysis_distinguishesSilenceFromVoiceEnergy() {
        val silent = ShortArray(320) { 0 }
        val silentStats = analyzePcmChunk(silent, silent.size)
        assertEquals(0, silentStats.peak)
        assertEquals(-96.0, computeRmsDb(silentStats.sumSquares, silent.size.toLong()), 0.01)

        val voice = ShortArray(320) { i -> if (i % 2 == 0) 6000 else -6000 }
        val voiceStats = analyzePcmChunk(voice, voice.size)
        assertEquals(6000, voiceStats.peak)
        val voiceDb = computeRmsDb(voiceStats.sumSquares, voice.size.toLong())
        assertTrue("Expected audible RMS dB > -20, got $voiceDb", voiceDb > -20.0)
    }

    @Test
    fun audioDiagnostics_classifiesVoiceSilenceAndMutedStates() {
        val voice = AudioDiagnostics(
            durationMs = 2000L,
            byteCount = 64_044,
            mimeType = "audio/wav",
            sampleRateHz = 16_000,
            audioSource = "MIC",
            peakAmplitude = 12_400,
            rmsDb = -18.5,
            activeFrameRatio = 0.65f,
            totalSamples = 32_000L,
            hasValidHeader = true,
            isMicMuted = false
        )
        assertTrue(voice.hasRealVoiceSignal)
        assertFalse(voice.looksSilent)
        assertTrue(voice.toSummary("gemini-4-hydrogen").contains("wav:ok"))
        assertTrue(voice.toSummary("gemini-4-hydrogen").contains("voice:65%"))

        val silent = voice.copy(
            peakAmplitude = 10,
            rmsDb = -72.0,
            activeFrameRatio = 0f
        )
        assertFalse(silent.hasRealVoiceSignal)
        assertTrue(silent.looksSilent)

        val muted = voice.copy(isMicMuted = true)
        assertFalse(muted.hasRealVoiceSignal)
        assertTrue(muted.toSummary().contains("MIC_MUTED"))

        val silenced = voice.copy(isClientSilenced = true)
        assertFalse(silenced.hasRealVoiceSignal)
        assertTrue(silenced.toSummary().contains("MIC_SILENCED_BY_OS"))
    }
}
