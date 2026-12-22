package app.vaani.platform

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.vaani.core.Cue
import app.vaani.core.FileStore
import app.vaani.core.Levels
import app.vaani.core.MicrophoneException
import app.vaani.core.Recorder
import app.vaani.core.Recording
import app.vaani.core.SAMPLE_RATE
import app.vaani.core.SecretStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.thread

/** App-private storage (no other app can read it; excluded from cloud backup in the manifest). */
class AndroidFileStore(context: Context) : FileStore {
    private val root = File(context.filesDir, "vaani").apply { mkdirs() }

    private fun resolve(name: String): File {
        val f = File(root, name).canonicalFile
        require(f.path.startsWith(root.canonicalPath)) { "Path escapes data dir" }
        return f
    }

    override fun readText(name: String): String? = resolve(name).takeIf { it.exists() }?.readText()
    override fun writeText(name: String, content: String) {
        val f = resolve(name); f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
    override fun writeBytes(name: String, bytes: ByteArray): String {
        val f = resolve(name); f.parentFile?.mkdirs(); f.writeBytes(bytes); return f.absolutePath
    }
    override fun readBytes(path: String): ByteArray? = File(path).canonicalFile.takeIf { it.path.startsWith(root.canonicalPath) && it.exists() }?.readBytes()
    override fun delete(path: String) { File(path).canonicalFile.takeIf { it.path.startsWith(root.canonicalPath) }?.delete() }
    override val locationDescription: String get() = "App-private storage"
}

/** The API key is encrypted with an AES-256-GCM key that never leaves the Android Keystore. */
class AndroidSecretStore(context: Context) : SecretStore {
    private val prefs = context.getSharedPreferences("vaani_secure", Context.MODE_PRIVATE)
    private val alias = "vaani_api_key_v1"
    @Volatile private var cache: String? = null
    @Volatile private var loaded = false

    override val backendName = "the Android Keystore"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun getApiKey(): String? {
        if (loaded) return cache
        cache = runCatching {
            val blob = prefs.getString("k", null) ?: return@runCatching null
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, 12)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            String(c.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
        }.getOrNull()
        loaded = true
        return cache
    }

    override fun setApiKey(key: String?) {
        if (key == null) {
            prefs.edit().remove("k").apply()
        } else {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            val enc = c.iv + c.doFinal(key.toByteArray(Charsets.UTF_8))
            prefs.edit().putString("k", Base64.encodeToString(enc, Base64.NO_WRAP)).apply()
        }
        cache = key; loaded = true
    }
}

class AndroidRecorder : Recorder {
    private var record: AudioRecord? = null
    @Volatile private var running = false
    private val buffer = ByteArrayOutputStream()
    private var worker: Thread? = null

    @SuppressLint("MissingPermission")
    override fun start(onLevel: (Float) -> Unit) {
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200) * 2)
        } catch (e: SecurityException) {
            throw MicrophoneException("Microphone permission is off. Allow it in Helium's setup.")
        }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); throw MicrophoneException("Couldn't open the microphone. Another app may be using it.") }
        r.startRecording()
        record = r; running = true
        buffer.reset()
        worker = thread(name = "vaani-mic", isDaemon = true) {
            val chunk = ByteArray(1600)
            while (running) {
                val n = r.read(chunk, 0, chunk.size)
                if (n > 0) {
                    synchronized(buffer) { buffer.write(chunk, 0, n) }
                    onLevel(Levels.rms(chunk, n))
                }
            }
        }
    }

    override fun stop(): Recording {
        running = false
        worker?.join(300)
        record?.let { runCatching { it.stop() }; it.release() }
        record = null
        val pcm = synchronized(buffer) { buffer.toByteArray() }
        return Recording(pcm, SAMPLE_RATE, Levels.peak(pcm))
    }

    override fun cancel() { stop() }
}

object AndroidCues {
    private val tg by lazy { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35) }.getOrNull() }
    fun play(cue: Cue) {
        val t = tg ?: return
        when (cue) {
            Cue.Start -> t.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            Cue.Stop -> t.startTone(ToneGenerator.TONE_PROP_ACK, 90)
            Cue.Error -> t.startTone(ToneGenerator.TONE_PROP_NACK, 120)
        }
    }
}
