package app.vaani.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

const val SAMPLE_RATE = 16_000

/** Raw 16-bit little-endian mono PCM captured from the microphone. */
class Recording(val pcm: ByteArray, val sampleRate: Int = SAMPLE_RATE, val peak: Float) {
    val durationMillis: Long get() = pcm.size / 2 * 1000L / sampleRate
}

/** A microphone. Implementations stream levels for the waveform while recording. */
interface Recorder {
    /** Starts capture. Throws [MicrophoneException] when the mic is unavailable or permission is missing. */
    fun start(onLevel: (Float) -> Unit)
    fun stop(): Recording
    fun cancel()
}

class MicrophoneException(message: String) : Exception(message)

object Wav {
    fun encode(pcm: ByteArray, sampleRate: Int = SAMPLE_RATE, channels: Int = 1, bits: Int = 16): ByteArray {
        val byteRate = sampleRate * channels * bits / 8
        val out = ByteArray(44 + pcm.size)
        fun str(o: Int, s: String) = s.forEachIndexed { i, c -> out[o + i] = c.code.toByte() }
        fun i32(o: Int, v: Int) { out[o] = v.toByte(); out[o + 1] = (v shr 8).toByte(); out[o + 2] = (v shr 16).toByte(); out[o + 3] = (v shr 24).toByte() }
        fun i16(o: Int, v: Int) { out[o] = v.toByte(); out[o + 1] = (v shr 8).toByte() }
        str(0, "RIFF"); i32(4, 36 + pcm.size); str(8, "WAVE")
        str(12, "fmt "); i32(16, 16); i16(20, 1); i16(22, channels); i32(24, sampleRate)
        i32(28, byteRate); i16(32, channels * bits / 8); i16(34, bits)
        str(36, "data"); i32(40, pcm.size)
        pcm.copyInto(out, 44)
        return out
    }

    /** Extracts the PCM payload of a RIFF/WAVE file by locating its "data" chunk. */
    fun decodePcm(wav: ByteArray): ByteArray {
        if (wav.size < 12 || wav[0] != 'R'.code.toByte() || wav[8] != 'W'.code.toByte()) return ByteArray(0)
        fun u32(o: Int) = (wav[o].toInt() and 0xff) or ((wav[o + 1].toInt() and 0xff) shl 8) or ((wav[o + 2].toInt() and 0xff) shl 16) or ((wav[o + 3].toInt() and 0xff) shl 24)
        var o = 12
        while (o + 8 <= wav.size) {
            val id = wav.decodeToString(o, o + 4)
            val len = u32(o + 4)
            if (id == "data") {
                val end = if (len < 0 || o + 8 + len > wav.size) wav.size else o + 8 + len
                return wav.copyOfRange(o + 8, end)
            }
            if (len < 0) break
            o += 8 + len + (len and 1)
        }
        return ByteArray(0)
    }
}

object Levels {
    /** RMS of a chunk of 16-bit PCM, normalised 0..1. */
    fun rms(buf: ByteArray, len: Int): Float {
        var sum = 0.0
        var n = 0
        var i = 0
        while (i + 1 < len) {
            val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
            sum += s.toDouble() * s
            n++
            i += 2
        }
        if (n == 0) return 0f
        return (sqrt(sum / n) / 32768.0).toFloat()
    }

    fun peak(buf: ByteArray): Float {
        var p = 0
        var i = 0
        while (i + 1 < buf.size) {
            val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
            p = max(p, abs(s))
            i += 2
        }
        return p / 32768f
    }

    /** Perceptual scaling so quiet speech still moves the waveform. */
    fun display(rms: Float): Float = (sqrt(rms.coerceIn(0f, 1f)) * 2.2f).coerceIn(0f, 1f)
}
