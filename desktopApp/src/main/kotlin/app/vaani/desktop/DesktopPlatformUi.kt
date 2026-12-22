package app.vaani.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.vaani.core.Repository
import app.vaani.platform.OS
import app.vaani.ui.GhostButton
import app.vaani.ui.KeyCaps
import app.vaani.ui.LocalExtra
import app.vaani.ui.PermissionStep
import app.vaani.ui.PlatformUi
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI

class DesktopPlatformUi(
    private val repo: Repository,
    private val hotkeys: HotkeyManager,
    private val paster: Paster,
    private val onOnboardedCb: () -> Unit,
    private val onHotkeysChanged: () -> Unit,
) : PlatformUi {
    override val isDesktop = true
    override val platformName = OS.label
    override val appVersion = BuildInfo.VERSION

    override val permissions: List<PermissionStep> = buildList {
        if (OS.isMac) {
            add(PermissionStep(
                "accessibility", "Accessibility",
                "Lets Helium notice your shortcut and paste text into the app you're using. Helium never reads your keystrokes.",
                "Open settings", isGranted = { MacAx.isTrusted() }, request = { MacAx.prompt() },
            ))
        }
        add(PermissionStep(
            "microphone", "Microphone",
            if (OS.isMac) "macOS asks the first time Helium listens. Audio is sent to Groq only while you hold the shortcut."
            else "Helium listens only while you hold the shortcut. Audio is sent to Groq for transcription and not stored.",
            "Test microphone", isGranted = { MicCheck.ok }, request = { MicCheck.test() },
        ))
        if (OS.isWayland) add(PermissionStep(
            "wayland", "Wayland paste helper",
            "On Wayland, install wtype or ydotool so Helium can paste. Without it, text is copied and you press Ctrl+V.",
            "How to install", isGranted = { listOf("wtype", "ydotool").any { t -> System.getenv("PATH").orEmpty().split(':').any { File(it, t).canExecute() } } },
            request = { openUrl("https://github.com/titan717/helium#linux-wayland") }, optional = true,
        ))
    }

    override fun openUrl(url: String) {
        if (!url.startsWith("https://") && !url.startsWith("x-apple.systempreferences:")) return
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url))
            else if (OS.isLinux) ProcessBuilder("xdg-open", url).start()
            else if (OS.isMac) ProcessBuilder("open", url).start()
        }
    }

    override fun copyToClipboard(text: String) = paster.setClipboard(text)

    private fun keys(command: Boolean): List<Int> {
        val s = repo.settings.value
        return (if (command) s.commandHotkey else s.hotkey).ifEmpty { if (command) HotkeyManager.DEFAULT_COMMAND else HotkeyManager.DEFAULT_DICTATE }
    }

    override fun hotkeyLabel(command: Boolean): String = HotkeyManager.label(keys(command))

    @Composable
    override fun HotkeyEditor(command: Boolean) {
        val settings by repo.settings.collectAsState()
        var recording by remember { mutableStateOf(false) }
        val current = HotkeyManager.label((if (command) settings.commandHotkey else settings.hotkey).ifEmpty { if (command) HotkeyManager.DEFAULT_COMMAND else HotkeyManager.DEFAULT_DICTATE })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (recording) Text("Press your new shortcut…  (Esc to cancel)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            else KeyCaps(current)
            if (!hotkeys.available) Text(hotkeys.error ?: "Shortcuts unavailable", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
            else GhostButton(if (recording) "Cancel" else "Change", {
                if (recording) { hotkeys.cancelCapture(); recording = false }
                else {
                    recording = true
                    hotkeys.captureNext { k ->
                        recording = false
                        val valid = k.isNotEmpty() && !(k.size == 1 && k[0] in HotkeyManager.MODIFIERS)
                        if (valid) {
                            repo.updateSettings { if (command) it.copy(commandHotkey = k) else it.copy(hotkey = k) }
                            onHotkeysChanged()
                        }
                    }
                }
            })
            if (!recording && (if (command) settings.commandHotkey else settings.hotkey).isNotEmpty()) GhostButton("Reset", {
                repo.updateSettings { if (command) it.copy(commandHotkey = emptyList()) else it.copy(hotkey = emptyList()) }
                onHotkeysChanged()
            })
        }
    }

    override fun onOnboarded() = onOnboardedCb()

    override fun supportsLaunchAtLogin() = true
    override fun setLaunchAtLogin(enabled: Boolean) { Autostart.set(enabled) }

    override fun exportText(fileName: String, content: String): String? {
        val fd = FileDialog(null as Frame?, "Export", FileDialog.SAVE).apply { file = fileName; isVisible = true }
        val dir = fd.directory ?: return null
        val f = File(dir, fd.file ?: return null)
        f.writeText(content)
        return f.absolutePath
    }

    override fun importText(): String? {
        val fd = FileDialog(null as Frame?, "Import", FileDialog.LOAD).apply { isVisible = true }
        val dir = fd.directory ?: return null
        val f = File(dir, fd.file ?: return null)
        if (f.length() > 5_000_000) return null
        return f.readText()
    }
}

/** macOS Accessibility trust via ApplicationServices (JNA ships with java-keyring). */
object MacAx {
    private interface AppServices : com.sun.jna.Library { fun AXIsProcessTrusted(): Boolean }
    private val lib: AppServices? by lazy {
        if (!OS.isMac) null else runCatching {
            com.sun.jna.Native.load("/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices", AppServices::class.java)
        }.getOrNull()
    }
    fun isTrusted(): Boolean = lib?.AXIsProcessTrusted() ?: true
    fun prompt() {
        runCatching { ProcessBuilder("open", "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility").start() }
    }
}

/** A one-second capture to confirm the microphone works (and trigger the macOS prompt). */
object MicCheck {
    @Volatile var ok: Boolean = false
        private set
    fun test() {
        Thread {
            runCatching {
                val r = app.vaani.platform.DesktopRecorder()
                r.start { }
                Thread.sleep(900)
                val rec = r.stop()
                ok = rec.pcm.isNotEmpty() && rec.peak > 0.0005f
            }.onFailure { ok = false }
        }.apply { isDaemon = true }.start()
    }
}

object Autostart {
    private val exe: String? get() = System.getProperty("jpackage.app-path")
    fun set(enabled: Boolean) {
        val path = exe ?: return
        val home = System.getProperty("user.home")
        runCatching {
            when {
                OS.isWindows -> if (enabled) ProcessBuilder("reg", "add", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", "Vaani", "/t", "REG_SZ", "/d", "\"$path\" --background", "/f").start()
                else ProcessBuilder("reg", "delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", "Vaani", "/f").start()
                OS.isMac -> {
                    val f = File(home, "Library/LaunchAgents/app.vaani.desktop.plist")
                    if (enabled) {
                        f.parentFile.mkdirs()
                        f.writeText("""<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict><key>Label</key><string>app.vaani.desktop</string>
<key>ProgramArguments</key><array><string>${xml(path)}</string><string>--background</string></array>
<key>RunAtLoad</key><true/></dict></plist>
""")
                    } else f.delete()
                }
                else -> {
                    val f = File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "autostart/vaani.desktop")
                    if (enabled) {
                        f.parentFile.mkdirs()
                        f.writeText("[Desktop Entry]\nType=Application\nName=Helium\nExec=\"$path\" --background\nX-GNOME-Autostart-enabled=true\n")
                    } else f.delete()
                }
            }
        }
    }
    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
