package app.vaani.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import app.vaani.core.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** Renders real screens to PNG for design review. Runs only when HELIUM_SHOTS is set to an output directory. */
class ShotsTest {
    private class MemFiles : FileStore {
        val m = HashMap<String, String>()
        override fun readText(name: String) = m[name]
        override fun writeText(name: String, content: String) { m[name] = content }
        override fun writeBytes(name: String, bytes: ByteArray) = name
        override fun readBytes(path: String): ByteArray? = null
        override fun delete(path: String) { m.remove(path) }
        override val locationDescription = "memory"
    }
    private class MemSecrets : SecretStore {
        var k: String? = "gsk_demo"
        override fun getApiKey() = k
        override fun setApiKey(key: String?) { k = key }
        override val backendName = "memory"
    }
    private class FakePlatform(override val isDesktop: Boolean) : PlatformUi {
        override val platformName = if (isDesktop) "macOS" else "Android"
        override val appVersion = "2.0.0"
        override val permissions = if (isDesktop) listOf(
            PermissionStep("a11y", "Accessibility", "Lets Helium paste into the app you're using.", "Open settings", { false }, {}),
        ) else listOf(
            PermissionStep("mic", "Microphone", "Helium listens only while the orb is lit.", "Allow", { false }, {}),
            PermissionStep("overlay", "Display over other apps", "Lets the bubble float next to the text box.", "Open settings", { false }, {}),
            PermissionStep("a11y", "Helium typing (Accessibility)", "Types your words into the focused text box.", "Open settings", { false }, {}),
            PermissionStep("battery", "Run in the background", "Keeps the bubble awake.", "Allow", { false }, {}, optional = true),
        )
        override fun openUrl(url: String) {}
        override fun copyToClipboard(text: String) {}
        override fun hotkeyLabel(command: Boolean) = if (!isDesktop) null else if (command) "Ctrl + Shift + K" else "Fn"
        override fun bubbleEnabled() = true
        override fun exportText(fileName: String, content: String): String? = null
        override fun importText(): String? = null
    }

    private fun controller(desktop: Boolean, onboarded: Boolean): AppController {
        var t = 1_766_400_000_000L
        val repo = Repository(MemFiles(), MemSecrets()) { t }
        repo.updateSettings { it.copy(onboarded = onboarded) }
        val samples = listOf(
            "Hey Maya, running ten minutes late, save me a seat by the window.",
            "Let's move the launch review to Thursday at 3 pm and loop in design.",
            "Thanks for the quick turnaround on the contract. I'll sign it tonight.",
        )
        samples.forEachIndexed { i, s ->
            repo.addHistory(HistoryItem("h$i", t - i * 3_600_000L, s, s, 4200, 640, CleanupMode.entries.first()))
        }
        val http = HttpClient(MockEngine { respondOk("") })
        val groq = GroqClient(http, repo::apiKey)
        val rec = object : Recorder {
            override fun start(onLevel: (Float) -> Unit) {}
            override fun stop() = Recording(ByteArray(0), peak = 0f)
            override fun cancel() {}
        }
        val engine = DictationEngine(repo, groq, { rec }, CoroutineScope(Dispatchers.Unconfined), { t })
        return AppController(repo, groq, engine, FakePlatform(desktop))
    }

    private fun shot(dir: File, name: String, w: Int, h: Int, density: Float, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(w, h, Density(density)) { content() }
        var img = scene.render(0)
        for (i in 1..40) img = scene.render(i * 50_000_000L)
        File(dir, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    @Test fun render() {
        val out = System.getenv("HELIUM_SHOTS")?.let(::File) ?: return
        out.mkdirs()
        // Desktop, wide
        Tab.entries.forEach { tab ->
            val app = controller(true, true)
            shot(out, "desktop-${tab.name.lowercase()}", 1200, 800, 1f) {
                HeliumTheme { Box(Modifier.fillMaxSize()) { MainShell(app, tab) } }
            }
        }
        for (step in 0..9) {
            val app = controller(true, false)
            shot(out, "desktop-onboarding-$step", 1200, 800, 1f) { HeliumTheme { Onboarding(app, step) } }
        }
        // Phone (412x892 dp at 2x)
        Tab.entries.forEach { tab ->
            val app = controller(false, true)
            shot(out, "phone-${tab.name.lowercase()}", 824, 1784, 2f) {
                HeliumTheme { Box(Modifier.fillMaxSize()) { MainShell(app, tab) } }
            }
        }
        for (step in 0..10) {
            val app = controller(false, false)
            shot(out, "phone-onboarding-$step", 824, 1784, 2f) { HeliumTheme { Onboarding(app, step) } }
        }
    }
}
