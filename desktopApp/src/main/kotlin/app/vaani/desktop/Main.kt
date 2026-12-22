package app.vaani.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.vaani.core.DictationEngine
import app.vaani.core.DictationState
import app.vaani.core.GroqClient
import app.vaani.core.HotkeyMode
import app.vaani.core.PillPosition
import app.vaani.core.Repository
import app.vaani.core.TextSink
import app.vaani.core.vaaniDefaults
import app.vaani.platform.DesktopCues
import app.vaani.platform.DesktopFileStore
import app.vaani.platform.DesktopRecorder
import app.vaani.platform.DesktopSecretStore
import app.vaani.platform.appDataDir
import app.vaani.platform.OS
import app.vaani.ui.AppController
import app.vaani.ui.DictationPill
import app.vaani.ui.HeliumApp
import app.vaani.ui.HeliumTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.awt.GraphicsEnvironment
import java.awt.SystemTray
import java.io.File
import java.io.RandomAccessFile
import kotlin.system.exitProcess

private fun acquireSingleInstance(): Boolean {
    val f = File(appDataDir(), "vaani.lock")
    val ch = RandomAccessFile(f, "rw").channel
    val lock = runCatching { ch.tryLock() }.getOrNull() ?: return false
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { lock.release(); ch.close() } })
    return true
}

/** Wires the global shortcut to the shared dictation engine. */
class DesktopDictation(private val repo: Repository, private val engine: DictationEngine, val hotkeys: HotkeyManager, val paster: Paster, private val scope: CoroutineScope) {
    private var pressedAt = 0L
    private val sink = TextSink { text -> paster.paste(text, repo.settings.value.restoreClipboard) }

    fun applyChords() {
        val s = repo.settings.value
        hotkeys.setChord("dictate", s.hotkey.ifEmpty { HotkeyManager.DEFAULT_DICTATE })
        hotkeys.setChord("command", s.commandHotkey.ifEmpty { HotkeyManager.DEFAULT_COMMAND })
    }

    fun install() {
        applyChords()
        hotkeys.onChord = { id, pressed -> scope.launch(Dispatchers.Main) { if (id == "command") command(pressed) else dictate(pressed) } }
        hotkeys.onEscape = { scope.launch(Dispatchers.Main) { if (engine.isListening) engine.cancel() } }
        hotkeys.onOtherKey = {
            scope.launch(Dispatchers.Main) {
                val st = engine.state.value
                // Another shortcut that happens to share our modifiers (e.g. Ctrl+Win+D): back off.
                if (st is DictationState.Listening && !st.handsFree && !st.command && System.currentTimeMillis() - pressedAt < 700) engine.cancel()
            }
        }
    }

    private fun listening() = engine.state.value as? DictationState.Listening

    private fun dictate(pressed: Boolean) {
        val mode = repo.settings.value.hotkeyMode
        val l = listening()
        if (pressed) {
            when {
                l != null && (mode == HotkeyMode.Toggle || l.handsFree) -> engine.stop()
                l == null && !engine.isBusy -> { pressedAt = System.currentTimeMillis(); engine.start(sink, handsFree = mode == HotkeyMode.Toggle) }
            }
        } else if (l != null && !l.handsFree && !l.command) {
            val held = System.currentTimeMillis() - pressedAt
            if (mode == HotkeyMode.Smart && held < 400) engine.setHandsFree() else engine.stop()
        }
    }

    /** Command Mode: press to start (hands-free), speak an instruction, press again to apply it to the selection. */
    private fun command(pressed: Boolean) {
        if (!pressed) return
        val l = listening()
        if (l != null) { engine.stop(); return }
        if (engine.isBusy) return
        engine.start(sink, selection = "", handsFree = true)
        scope.launch { engine.updateSelection(paster.copySelection()) }
    }

    fun toggleFromTray() {
        if (engine.isListening) engine.stop() else engine.start(sink, handsFree = true)
    }
}

fun main(args: Array<String>) {
    if (!acquireSingleInstance()) {
        System.err.println("Helium is already running. Look for it in your menu bar or system tray.")
        exitProcess(0)
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repo = Repository(DesktopFileStore(), DesktopSecretStore(), System::currentTimeMillis)
    val http = HttpClient(OkHttp) { vaaniDefaults() }
    val groq = GroqClient(http, repo::apiKey)
    val engine = DictationEngine(repo, groq, { System.getenv("VAANI_TEST_AUDIO")?.takeIf { it.isNotBlank() }?.let { System.err.println("Helium: VAANI_TEST_AUDIO is set; the microphone is replaced by a test file."); app.vaani.platform.FileRecorder(it) } ?: DesktopRecorder() }, scope, System::currentTimeMillis, DesktopCues::play)
    engine.appResolver = { activeWindowTitle() }
    val hotkeys = HotkeyManager()
    val paster = Paster(hotkeys)
    val dictation = DesktopDictation(repo, engine, hotkeys, paster, scope)
    if (System.getenv("VAANI_NO_HOOK") == null) hotkeys.start()
    dictation.install()

    val background = "--background" in args && repo.settings.value.onboarded
    val trayOk = SystemTray.isSupported()

    application {
        var windowVisible by remember { mutableStateOf(!background) }
        val platform = remember {
            DesktopPlatformUi(repo, hotkeys, paster, onOnboardedCb = { }, onHotkeysChanged = { dictation.applyChords() })
        }
        val app = remember { AppController(repo, groq, engine, platform) }
        val icon = remember { BitmapPainter(Thread.currentThread().contextClassLoader.getResourceAsStream("helium.png")!!.use(::loadImageBitmap)) }
        val quit = { hotkeys.stop(); http.close(); exitApplication() }

        if (trayOk) Tray(icon = icon, tooltip = "Helium: hold ${platform.hotkeyLabel()} to dictate", onAction = { windowVisible = true }, menu = {
            Item("Open Helium", onClick = { windowVisible = true })
            Item("Start / stop dictation", onClick = { dictation.toggleFromTray() })
            Separator()
            Item("Quit Helium", onClick = quit)
        })

        val state = rememberWindowState(size = DpSize(1100.dp, 760.dp), position = WindowPosition(Alignment.Center))
        Window(
            onCloseRequest = { if (trayOk && repo.settings.value.onboarded) windowVisible = false else quit() },
            visible = windowVisible, state = state, title = "Helium", icon = icon,
        ) {
            window.minimumSize = java.awt.Dimension(420, 560)
            HeliumApp(app)
        }

        Overlay(app)
    }
}

@Composable
private fun Overlay(app: AppController) {
    val st by app.engine.state.collectAsState()
    val settings by app.repo.settings.collectAsState()
    val visible = st !is DictationState.Idle
    val w = 460; val h = 96
    val pos = remember(settings.pillPosition) {
        val b = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull() ?: java.awt.Rectangle(0, 0, 1280, 800)
        val x = when (settings.pillPosition) {
            PillPosition.BottomLeft -> b.x + 24
            PillPosition.BottomRight -> b.x + b.width - w - 24
            else -> b.x + (b.width - w) / 2
        }
        val y = if (settings.pillPosition == PillPosition.TopCenter) b.y + 24 else b.y + b.height - h - 28
        WindowPosition(x.dp, y.dp)
    }
    val ws = rememberWindowState(size = DpSize(w.dp, h.dp), position = pos)
    LaunchedEffect(pos) { ws.position = pos }
    Window(
        onCloseRequest = {}, visible = visible, state = ws, title = "Helium dictation",
        undecorated = true, transparent = true, alwaysOnTop = true, focusable = false, resizable = false,
    ) {
        LaunchedEffect(Unit) { window.focusableWindowState = false; window.isAutoRequestFocus = false }
        HeliumTheme(settings.theme) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val hint = (st as? DictationState.Listening)?.let { l ->
                    when {
                        l.command -> "Say what to do · ${app.platform.hotkeyLabel(true)} to apply"
                        l.handsFree -> "Hands-free · press ${app.platform.hotkeyLabel()} to finish · Esc cancels"
                        else -> "Release to insert · Esc cancels"
                    }
                }
                DictationPill(st, hint = hint)
            }
        }
    }
}

/** Best-effort title of the frontmost window, used to pick a per-app style. Never blocks dictation. */
private fun activeWindowTitle(): String? = runCatching {
    val cmd = when {
        OS.isMac -> listOf("osascript", "-e", "tell application \"System Events\" to get name of first application process whose frontmost is true")
        OS.isWindows -> listOf("powershell", "-NoProfile", "-NonInteractive", "-Command",
            "Add-Type -Name W -Namespace H -MemberDefinition '[DllImport(\"user32.dll\")]public static extern System.IntPtr GetForegroundWindow();[DllImport(\"user32.dll\")]public static extern int GetWindowText(System.IntPtr h,System.Text.StringBuilder s,int n);';" +
                "\$b=New-Object System.Text.StringBuilder 512;[void][H.W]::GetWindowText([H.W]::GetForegroundWindow(),\$b,512);\$b.ToString()")
        else -> listOf("xdotool", "getactivewindow", "getwindowname")
    }
    val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
    if (!p.waitFor(1500, java.util.concurrent.TimeUnit.MILLISECONDS)) { p.destroyForcibly(); return null }
    p.inputStream.bufferedReader().readText().trim().takeIf { it.isNotEmpty() && p.exitValue() == 0 }
}.getOrNull()
