package app.vaani.desktop

import app.vaani.platform.OS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.event.KeyEvent
import java.util.concurrent.TimeUnit

/**
 * Inserts text into whichever app has focus: save clipboard → set text → wait for the user's
 * modifier keys to be released → send the paste shortcut → restore the previous clipboard.
 * Pattern observed in OpenWhispr's shipped clipboard.js (REA evidence ev_eb1b54d4…), reimplemented.
 */
class Paster(private val hotkeys: HotkeyManager) {
    private val clipboard get() = Toolkit.getDefaultToolkit().systemClipboard
    private val robot: Robot? = runCatching { Robot().apply { autoDelay = 8 } }.getOrNull()

    private val toolCache = mutableMapOf<String, Boolean>()
    /** [cmd] is always one of our own constants, never user input. */
    private fun has(cmd: String): Boolean = toolCache.getOrPut(cmd) {
        System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator).any { java.io.File(it, cmd).canExecute() }
    }

    private fun run(vararg cmd: String, timeoutMs: Long = 1500): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) { p.destroy(); return null }
        if (p.exitValue() != 0) null else p.inputStream.bufferedReader().readText()
    }.getOrNull()

    fun readClipboardText(): String? = runCatching {
        val t = clipboard.getContents(null)
        if (t != null && t.isDataFlavorSupported(DataFlavor.stringFlavor)) t.getTransferData(DataFlavor.stringFlavor) as String else null
    }.getOrNull()

    fun setClipboard(text: String) { runCatching { clipboard.setContents(StringSelection(text), null) } }

    private suspend fun awaitModifierRelease() {
        var waited = 0
        while (hotkeys.modifiersDown() && waited < 1500) { delay(15); waited += 15 }
        delay(30)
    }

    private fun isLinuxTerminal(): Boolean {
        if (!OS.isLinux) return false
        val cls = run("xdotool", "getactivewindow", "getwindowclassname")?.lowercase() ?: return false
        return TERMINALS.any { cls.contains(it) }
    }

    private fun chord(vararg keys: Int) {
        val r = robot ?: return
        keys.forEach { r.keyPress(it) }
        keys.reversed().forEach { r.keyRelease(it) }
    }

    /** Returns true when a paste keystroke was sent; false when the text was only left on the clipboard. */
    suspend fun paste(text: String, restore: Boolean): Boolean = withContext(Dispatchers.IO) {
        val previous: Transferable? = if (restore) runCatching { clipboard.getContents(null) }.getOrNull() else null
        setClipboard(text)
        awaitModifierRelease()
        val sent = when {
            OS.isWayland && has("wtype") -> run("wtype", "-M", "ctrl", "v", "-m", "ctrl") != null
            OS.isWayland && has("ydotool") -> run("ydotool", "key", "29:1", "47:1", "47:0", "29:0") != null
            robot == null -> false
            OS.isMac -> { chord(KeyEvent.VK_META, KeyEvent.VK_V); true }
            isLinuxTerminal() -> { chord(KeyEvent.VK_CONTROL, KeyEvent.VK_SHIFT, KeyEvent.VK_V); true }
            else -> { chord(KeyEvent.VK_CONTROL, KeyEvent.VK_V); true }
        }
        if (sent && restore && previous != null) {
            delay(450)
            runCatching { clipboard.setContents(previous, null) }
        }
        sent
    }

    /** Copies the current selection in the focused app (for Command Mode). Empty when nothing is selected. */
    suspend fun copySelection(): String = withContext(Dispatchers.IO) {
        val before = readClipboardText()
        val marker = "\u2063vaani-${System.nanoTime()}"
        setClipboard(marker)
        awaitModifierRelease()
        if (OS.isMac) chord(KeyEvent.VK_META, KeyEvent.VK_C) else chord(KeyEvent.VK_CONTROL, KeyEvent.VK_C)
        var sel: String? = null
        repeat(12) { if (sel == null) { delay(25); readClipboardText()?.takeIf { it != marker }?.let { sel = it } } }
        if (before != null) setClipboard(before)
        sel.orEmpty()
    }

    companion object {
        private val TERMINALS = listOf("terminal", "konsole", "alacritty", "kitty", "xterm", "terminator", "tilix", "wezterm", "foot", "urxvt", "ghostty", "gnome-terminal", "xfce4-terminal")
    }
}
