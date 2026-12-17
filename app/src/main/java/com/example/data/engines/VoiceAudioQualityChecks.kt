package com.example.data.engines

import java.io.File
import java.io.FileInputStream

/** Structural checks for the PCM WAV files emitted by AURORA's local TTS engines. */
internal object VoiceAudioQualityChecks {
    fun hasValidPcmWavHeader(file: File): Boolean {
        if (!file.isFile || file.length() < 44L) return false
        val header = ByteArray(44)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) return false
                offset += count
            }
        }
        return hasValidPcmWavHeader(header)
    }

    fun hasValidPcmWavHeader(header: ByteArray): Boolean {
        if (header.size < 44) return false
        fun ascii(offset: Int, value: String): Boolean =
            value.indices.all { header[offset + it].toInt().toChar() == value[it] }
        fun u16(offset: Int): Int =
            (header[offset].toInt() and 0xff) or ((header[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (header[offset].toLong() and 0xff) or
                ((header[offset + 1].toLong() and 0xff) shl 8) or
                ((header[offset + 2].toLong() and 0xff) shl 16) or
                ((header[offset + 3].toLong() and 0xff) shl 24)

        return ascii(0, "RIFF") &&
            ascii(8, "WAVE") &&
            ascii(12, "fmt ") &&
            u32(16) == 16L &&
            u16(20) == 1 &&
            u16(22) in 1..2 &&
            u32(24) > 0L &&
            u16(34) == 16 &&
            ascii(36, "data") &&
            u32(40) > 0L
    }
}
