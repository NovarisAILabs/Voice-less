package com.example

import com.example.data.engines.VoiceAudioQualityChecks
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraVoiceAudioQualityTest {
    @Test
    fun pcmWavHeaderCheckAcceptsValidMonoPcmAndRejectsInvalidBytes() {
        val header = wavHeader(dataBytes = 2)
        assertTrue(VoiceAudioQualityChecks.hasValidPcmWavHeader(header))
        assertFalse(VoiceAudioQualityChecks.hasValidPcmWavHeader(ByteArray(44)))
    }

    @Test
    fun pcmWavHeaderRejectsInconsistentRiffLengthAndInvalidSampleRate() {
        val badLength = wavHeader(dataBytes = 2).also { it[4] = 0 }
        val badRate = wavHeader(dataBytes = 2).also {
            it[24] = 0; it[25] = 0; it[26] = 0; it[27] = 0
        }
        assertFalse(VoiceAudioQualityChecks.hasValidPcmWavHeader(badLength))
        assertFalse(VoiceAudioQualityChecks.hasValidPcmWavHeader(badRate))
    }

    @Test
    fun wavInspectorReportsDurationAndSignalLevels() {
        val header = wavHeader(dataBytes = 4)
        val file = File.createTempFile("aurora-voice-quality", ".wav")
        try {
            file.writeBytes(header + byteArrayOf(0x00, 0x40, 0x00, 0x80.toByte()))
            val report = VoiceAudioQualityChecks.inspect(file)
            assertTrue(report != null)
            assertEquals(24000, report!!.sampleRateHz)
            assertEquals(1, report.channels)
            assertEquals(16, report.bitsPerSample)
            assertEquals(4.0 / 48000.0, report.durationSeconds, 0.0000001)
            assertEquals(1.0, report.peakAmplitude, 0.0001)
            assertTrue(report.rmsAmplitude > 0.7 && report.rmsAmplitude < 0.8)
        } finally {
            file.delete()
        }
    }

    private fun wavHeader(dataBytes: Int): ByteArray {
        val header = ByteArray(44)
        fun putAscii(offset: Int, value: String) {
            value.forEachIndexed { index, char -> header[offset + index] = char.code.toByte() }
        }
        fun put16(offset: Int, value: Int) {
            header[offset] = value.toByte()
            header[offset + 1] = (value shr 8).toByte()
        }
        fun put32(offset: Int, value: Int) {
            repeat(4) { index -> header[offset + index] = (value shr (8 * index)).toByte() }
        }
        putAscii(0, "RIFF"); put32(4, 36 + dataBytes); putAscii(8, "WAVE")
        putAscii(12, "fmt "); put32(16, 16); put16(20, 1); put16(22, 1)
        put32(24, 24000); put32(28, 48000); put16(32, 2); put16(34, 16)
        putAscii(36, "data"); put32(40, dataBytes)
        return header
    }
}
