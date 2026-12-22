package app.vaani.platform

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
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object OS {
    private val name = System.getProperty("os.name").lowercase()
    val isMac = name.contains("mac")
    val isWindows = name.contains("win")
    val isLinux = !isMac && !isWindows
    val isWayland: Boolean get() = isLinux && (System.getenv("WAYLAND_DISPLAY") != null || System.getenv("XDG_SESSION_TYPE") == "wayland")
    val label = when { isMac -> "macOS"; isWindows -> "Windows"; else -> "Linux" }
}

fun appDataDir(): File {
    val home = System.getProperty("user.home")
    fun at(name: String) = when {
        OS.isWindows -> File(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", name.replaceFirstChar { it.uppercase() })
        OS.isMac -> File(home, "Library/Application Support/" + name.replaceFirstChar { it.uppercase() })
        else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", name)
    }
    val dir = at("helium")
    // v1 was called Vaani: move its data over once so settings, history and the dictionary survive the rename.
    val legacy = at("vaani")
    if (!dir.exists() && legacy.isDirectory) runCatching { if (!legacy.renameTo(dir)) legacy.copyRecursively(dir, overwrite = false) }
    dir.mkdirs()
    restrict(dir, dir = true)
    return dir
}

/** Owner-only permissions on POSIX systems; Windows %APPDATA% is already per-user. */
internal fun restrict(f: File, dir: Boolean) {
    runCatching { Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString(if (dir) "rwx------" else "rw-------")) }
}

class DesktopFileStore(private val root: File = appDataDir()) : FileStore {
    private fun resolve(name: String): File {
        val f = File(root, name).canonicalFile
        require(f.path.startsWith(root.canonicalPath)) { "Path escapes data dir" }
        return f
    }

    override fun readText(name: String): String? = resolve(name).takeIf { it.exists() }?.readText()

    override fun writeText(name: String, content: String) {
        val f = resolve(name)
        f.parentFile.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(content)
        restrict(tmp, false)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    override fun writeBytes(name: String, bytes: ByteArray): String {
        val f = resolve(name)
        f.parentFile.mkdirs(); restrict(f.parentFile, true)
        f.writeBytes(bytes); restrict(f, false)
        return f.absolutePath
    }

    override fun readBytes(path: String): ByteArray? = File(path).canonicalFile.takeIf { it.path.startsWith(root.canonicalPath) && it.exists() }?.readBytes()

    override fun delete(path: String) {
        val f = File(path).canonicalFile
        if (f.path.startsWith(root.canonicalPath)) f.delete()
    }

    override val locationDescription: String get() = root.absolutePath
}

/**
 * Stores the API key in the OS credential store (macOS Keychain, Windows Credential Manager,
 * Linux Secret Service). Falls back to an owner-only file when no keyring is available.
 */
class DesktopSecretStore(private val dir: File = appDataDir()) : SecretStore {
    private val service = "app.vaani"
    private val account = "groq-api-key"
    private val keyring: com.github.javakeyring.Keyring? = runCatching { com.github.javakeyring.Keyring.create() }.getOrNull()
    private var keyringWorks = keyring != null
    private val fallback = File(dir, "secret.key")
    @Volatile private var cache: String? = null
    @Volatile private var loaded = false

    override val backendName: String
        get() = if (keyringWorks) when { OS.isMac -> "your macOS Keychain"; OS.isWindows -> "Windows Credential Manager"; else -> "your system keyring" }
        else "an owner-only file on this device"

    override fun getApiKey(): String? {
        if (loaded) return cache
        val v = if (keyringWorks) runCatching { keyring!!.getPassword(service, account) }.getOrElse { null } else null
        cache = v ?: fallback.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
        loaded = true
        return cache
    }

    override fun setApiKey(key: String?) {
        if (keyringWorks) {
            val ok = runCatching {
                if (key == null) runCatching { keyring!!.deletePassword(service, account) } else keyring!!.setPassword(service, account, key)
            }.isSuccess
            if (!ok) keyringWorks = false
        }
        if (!keyringWorks && key != null) {
            fallback.writeText(key); restrict(fallback, false)
        } else fallback.delete()
        cache = key; loaded = true
    }
}

/** Microphone capture through Java Sound. 16 kHz, 16-bit mono, which is what Whisper wants. */
class DesktopRecorder : Recorder {
    private var line: TargetDataLine? = null
    @Volatile private var running = false
    private val buffer = ByteArrayOutputStream()
    private var worker: Thread? = null
    private var peak = 0f

    override fun start(onLevel: (Float) -> Unit) {
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(TargetDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) throw MicrophoneException("No microphone found. Plug one in or check your sound settings.")
        val l = try {
            (AudioSystem.getLine(info) as TargetDataLine).also { it.open(format, 3200); it.start() }
        } catch (e: Exception) {
            throw MicrophoneException(if (OS.isMac) "Microphone blocked. Allow Helium in System Settings → Privacy & Security → Microphone." else "Couldn't open the microphone: ${e.message}")
        }
        line = l
        running = true
        buffer.reset(); peak = 0f
        worker = thread(name = "helium-mic", isDaemon = true) {
            val chunk = ByteArray(1600) // 50 ms
            while (running) {
                val n = l.read(chunk, 0, chunk.size)
                if (n > 0) {
                    synchronized(buffer) { buffer.write(chunk, 0, n) }
                    val r = Levels.rms(chunk, n)
                    if (r > peak) peak = r
                    onLevel(r)
                }
            }
        }
    }

    override fun stop(): Recording {
        running = false
        line?.let { runCatching { it.stop(); it.close() } }
        worker?.join(300)
        line = null
        val pcm = synchronized(buffer) { buffer.toByteArray() }
        return Recording(pcm, SAMPLE_RATE, Levels.peak(pcm))
    }

    override fun cancel() { stop() }
}

/** Short synthesised cues; no audio assets to ship. */
object DesktopCues {
    fun play(cue: Cue) {
        thread(isDaemon = true, name = "helium-cue") {
            runCatching {
                val (f1, f2) = when (cue) { Cue.Start -> 660.0 to 990.0; Cue.Stop -> 880.0 to 587.0; Cue.Error -> 330.0 to 247.0 }
                val rate = 44100
                val ms = 140
                val n = rate * ms / 1000
                val out = ByteArray(n * 2)
                for (i in 0 until n) {
                    val t = i.toDouble() / rate
                    val f = if (i < n / 2) f1 else f2
                    val env = (1 - exp(-t * 400)) * exp(-t * 18)
                    val s = (sin(2 * PI * f * t) * env * 0.18 * Short.MAX_VALUE).toInt()
                    out[i * 2] = s.toByte(); out[i * 2 + 1] = (s shr 8).toByte()
                }
                val fmt = AudioFormat(rate.toFloat(), 16, 1, true, false)
                val line = AudioSystem.getSourceDataLine(fmt)
                line.open(fmt); line.start(); line.write(out, 0, out.size); line.drain(); line.close()
            }
        }
    }
}

/** Test-only recorder used when VAANI_TEST_AUDIO points at a 16 kHz mono WAV (CI and headless QA). */
private const val MAX_TEST_WAV = 25L * 1024 * 1024

class FileRecorder(private val path: String) : Recorder {
    @Volatile private var running = false
    override fun start(onLevel: (Float) -> Unit) {
        running = true
        thread(isDaemon = true) { while (running) { onLevel(0.05f + (Math.random() * 0.1).toFloat()); Thread.sleep(50) } }
    }
    override fun stop(): Recording {
        running = false
        val f = File(path)
        // Only a regular, bounded .wav file is accepted; anything else records silence.
        val ok = f.isFile && f.name.endsWith(".wav", ignoreCase = true) && f.length() in 44..MAX_TEST_WAV
        val pcm = if (ok) app.vaani.core.Wav.decodePcm(f.readBytes()) else ByteArray(0)
        return Recording(pcm, SAMPLE_RATE, Levels.peak(pcm))
    }
    override fun cancel() { running = false }
}
