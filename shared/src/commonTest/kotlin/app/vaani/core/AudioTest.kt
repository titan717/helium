package app.vaani.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioTest {
    @Test fun wavRoundTrip() {
        val pcm = ByteArray(3200) { (it % 251).toByte() }
        val wav = Wav.encode(pcm)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertContentEquals(pcm, Wav.decodePcm(wav))
    }

    @Test fun decodeSkipsExtraChunks() {
        val pcm = ByteArray(10) { it.toByte() }
        val base = Wav.encode(pcm)
        // Insert a LIST chunk between fmt and data, as sox and many recorders do.
        val list = "LIST".encodeToByteArray() + byteArrayOf(4, 0, 0, 0) + "INFO".encodeToByteArray()
        val withList = base.copyOfRange(0, 36) + list + base.copyOfRange(36, base.size)
        assertContentEquals(pcm, Wav.decodePcm(withList))
    }

    @Test fun garbageDecodesToEmpty() {
        assertEquals(0, Wav.decodePcm(ByteArray(5)).size)
        assertEquals(0, Wav.decodePcm("not a wav file at all".encodeToByteArray()).size)
    }

    @Test fun levels() {
        val silent = ByteArray(1000)
        assertEquals(0f, Levels.rms(silent, silent.size))
        val loud = ByteArray(1000) { if (it % 2 == 1) 0x40 else 0 }
        assertTrue(Levels.rms(loud, loud.size) > 0.4f)
        assertTrue(Levels.peak(loud) > 0.4f)
    }
}
