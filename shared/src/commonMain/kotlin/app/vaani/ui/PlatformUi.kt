package app.vaani.ui

import androidx.compose.runtime.Composable
import app.vaani.core.DictationEngine
import app.vaani.core.GroqClient
import app.vaani.core.Repository

/** A permission or system setup step shown during onboarding and in Settings. */
class PermissionStep(
    val id: String,
    val title: String,
    val why: String,
    val actionLabel: String,
    val isGranted: () -> Boolean,
    val request: () -> Unit,
    val optional: Boolean = false,
)

/** What the shared UI needs from each platform. */
interface PlatformUi {
    val isDesktop: Boolean
    val platformName: String
    val appVersion: String
    val permissions: List<PermissionStep>
    fun openUrl(url: String)
    fun copyToClipboard(text: String)

    /** Human label for the main dictation shortcut, e.g. "Ctrl + Shift + Space". Null on mobile. */
    fun hotkeyLabel(command: Boolean = false): String? = null

    /** Desktop: a control that records a new shortcut. Mobile: nothing. */
    @Composable
    fun HotkeyEditor(command: Boolean) {}

    /** Mobile: turn the floating bubble on/off. */
    fun bubbleEnabled(): Boolean = false
    fun setBubbleEnabled(enabled: Boolean) {}

    /** Called whenever onboarding finishes so the platform can start background services. */
    fun onOnboarded() {}

    /** Optional: launch at login (desktop). */
    fun supportsLaunchAtLogin(): Boolean = false
    fun setLaunchAtLogin(enabled: Boolean) {}

    /** Save a text export; returns a description of where it went. */
    fun exportText(fileName: String, content: String): String?
    fun importText(): String?
}

/** Everything the UI needs, created once per process. */
class AppController(
    val repo: Repository,
    val groq: GroqClient,
    val engine: DictationEngine,
    val platform: PlatformUi,
)
