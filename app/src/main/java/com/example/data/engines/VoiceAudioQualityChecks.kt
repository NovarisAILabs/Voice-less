package com.example.data.engines

import java.io.File
import java.io.FileInputStream
import kotlin.math.sqrt

/** Metadata and signal-level diagnostics for generated PCM WAV files. */
internal data class PcmWavReport(
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val durationSeconds: Double,
    val peakAmplitude: Double,
    val rmsAmplitude: Double
)

/** Structural and basic signal checks for the PCM WAV files emitted by AURORA TTS. */
internal object VoiceAudioQualityChecks {
    private data class Header(
        val sampleRateHz: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val dataBytes: Long
    )

    fun hasValidPcmWavHeader(file: File): Boolean = inspect(file) != null

    fun inspect(file: File): PcmWavReport? {
        if (!file.isFile || file.length() < 46L) return null
        return runCatching {
            FileInputStream(file).use { input ->
                val headerBytes = ByteArray(44)
                var offset = 0
                while (offset < headerBytes.size) {
                    val count = input.read(headerBytes, offset, headerBytes.size - offset)
                    if (count < 0) return null
                    offset += count
                }
                val header = parseHeader(headerBytes, file.length()) ?: return null
                var remaining = header.dataBytes
                var peak = 0.0
                var sumSquares = 0.0
                var sampleCount = 0L
                val buffer = ByteArray(16 * 1024)
                while (remaining > 0L) {
                    val wanted = minOf(buffer.size.toLong(), remaining).toInt()
                    val count = input.read(buffer, 0, wanted)
                    if (count < 0) return null
                    var index = 0
                    while (index + 1 < count) {
                        val raw = (buffer[index].toInt() and 0xff) or
                            (buffer[index + 1].toInt() shl 8)
                        val signed = if (raw >= 0x8000) raw - 0x10000 else raw
                        val normalized = signed / 32768.0
                        val magnitude = kotlin.math.abs(normalized)
                        if (magnitude > peak) peak = magnitude
                        sumSquares += normalized * normalized
                        sampleCount++
                        index += 2
                    }
                    remaining -= count
                }
                if (sampleCount == 0L) return null
                val bytesPerSecond = header.sampleRateHz.toLong() * header.channels * 2L
                PcmWavReport(
                    sampleRateHz = header.sampleRateHz,
                    channels = header.channels,
                    bitsPerSample = header.bitsPerSample,
                    durationSeconds = header.dataBytes.toDouble() / bytesPerSecond,
                    peakAmplitude = peak,
                    rmsAmplitude = sqrt(sumSquares / sampleCount)
                )
            }
        }.getOrNull()
    }

    fun hasValidPcmWavHeader(header: ByteArray): Boolean =
        parseHeader(header, 44L + readU32(header, 40)) != null

    private fun parseHeader(header: ByteArray, actualFileBytes: Long): Header? {
        if (header.size < 44) return null
        fun ascii(offset: Int, value: String): Boolean =
            value.indices.all { header[offset + it].toInt().toChar() == value[it] }
        fun u16(offset: Int): Int =
            (header[offset].toInt() and 0xff) or ((header[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long = readU32(header, offset)

        val channels = u16(22)
        val sampleRate = u32(24)
        val byteRate = u32(28)
        val blockAlign = u16(32)
        val bits = u16(34)
        val dataBytes = u32(40)
        if (!ascii(0, "RIFF") || !ascii(8, "WAVE") || !ascii(12, "fmt ") ||
            !ascii(36, "data") || u32(4) != actualFileBytes - 8L ||
            u32(16) != 16L || u16(20) != 1 || channels !in 1..2 ||
            sampleRate !in 8_000L..192_000L || bits != 16 ||
            blockAlign != channels * 2 || byteRate != sampleRate * blockAlign ||
            dataBytes <= 0L || dataBytes % blockAlign != 0L ||
            actualFileBytes != 44L + dataBytes
        ) return null

        return Header(sampleRate.toInt(), channels, bits, dataBytes)
    }

    private fun readU32(bytes: ByteArray, offset: Int): Long {
        if (bytes.size < offset + 4) return -1L
        return (bytes[offset].toLong() and 0xff) or
            ((bytes[offset + 1].toLong() and 0xff) shl 8) or
            ((bytes[offset + 2].toLong() and 0xff) shl 16) or
            ((bytes[offset + 3].toLong() and 0xff) shl 24)
    }
}
