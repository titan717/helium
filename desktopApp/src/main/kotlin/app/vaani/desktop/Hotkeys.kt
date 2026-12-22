package app.vaani.desktop

import app.vaani.platform.OS
import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.NativeHookException
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Global shortcut listener built on JNativeHook. It only tracks which keys are down; it never
 * records or stores what you type. Chords are compared as sets of normalised key codes.
 */
class HotkeyManager {
    private val down: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val chords = mutableMapOf<String, Set<Int>>()
    private val active = mutableSetOf<String>()

    /** Called on the hook thread when a chord becomes fully pressed or is released. */
    var onChord: (id: String, pressed: Boolean) -> Unit = { _, _ -> }
    /** Called for every non-modifier key pressed while a chord is held (used to detect other shortcuts). */
    var onOtherKey: (code: Int) -> Unit = {}
    var onEscape: () -> Unit = {}

    private var capture: ((List<Int>) -> Unit)? = null
    private val captured = linkedSetOf<Int>()
    var available = false
        private set
    var error: String? = null
        private set

    fun start() {
        Logger.getLogger(GlobalScreen::class.java.`package`.name).apply { level = Level.WARNING; useParentHandlers = false }
        try {
            GlobalScreen.registerNativeHook()
            GlobalScreen.addNativeKeyListener(listener)
            available = true
        } catch (e: NativeHookException) {
            available = false
            error = if (OS.isMac) "Allow Helium under System Settings → Privacy & Security → Accessibility, then restart Helium."
            else if (OS.isWayland) "Global shortcuts need an X11 session or XWayland focus on Wayland."
            else e.message
        } catch (e: Throwable) {
            available = false; error = e.message
        }
    }

    fun stop() { runCatching { GlobalScreen.unregisterNativeHook() } }

    fun setChord(id: String, keys: List<Int>) { synchronized(chords) { chords[id] = keys.map(::normalize).toSet() } }

    /** True while any modifier is physically held. Used to wait before sending the paste shortcut. */
    fun modifiersDown(): Boolean = down.any { it in MODIFIERS }

    /** Records the next chord the user presses (released when every key is up). */
    fun captureNext(done: (List<Int>) -> Unit) { captured.clear(); capture = done }
    fun cancelCapture() { capture = null; captured.clear() }

    private val listener = object : NativeKeyListener {
        override fun nativeKeyPressed(e: NativeKeyEvent) {
            val code = normalize(e.keyCode)
            if (code == NativeKeyEvent.VC_UNDEFINED) return
            down += code
            capture?.let {
                if (code == NativeKeyEvent.VC_ESCAPE && captured.isEmpty()) { cancelCapture(); return }
                captured += code
                return
            }
            if (code == NativeKeyEvent.VC_ESCAPE) onEscape()
            evaluate(code)
        }

        override fun nativeKeyReleased(e: NativeKeyEvent) {
            val code = normalize(e.keyCode)
            down -= code
            capture?.let { cb ->
                if (down.isEmpty() && captured.isNotEmpty()) {
                    val keys = captured.sortedWith(compareBy({ it !in MODIFIERS }, { MODIFIERS.indexOf(it) }))
                    capture = null
                    cb(keys)
                }
                return
            }
            evaluate(null)
        }
    }

    private fun evaluate(pressedCode: Int?) {
        val snapshot = synchronized(chords) { chords.toMap() }
        for ((id, keys) in snapshot) {
            if (keys.isEmpty()) continue
            val match = down.containsAll(keys)
            if (match && id !in active) {
                // Prefer the more specific chord when one is a subset of another (e.g. Ctrl+Win vs Ctrl+Win+Alt).
                val moreSpecific = snapshot.any { (oid, ok) -> oid != id && ok.size > keys.size && down.containsAll(ok) }
                if (moreSpecific) continue
                val superseded = active.filter { snapshot[it]?.let { k -> k.size < keys.size } == true }
                superseded.forEach { active -= it; onChord(it, false) }
                active += id; onChord(id, true)
            } else if (!match && id in active) {
                active -= id; onChord(id, false)
            } else if (match && pressedCode != null && pressedCode !in keys) {
                onOtherKey(pressedCode)
            }
        }
    }

    companion object {
        val CTRL = NativeKeyEvent.VC_CONTROL
        val SHIFT = NativeKeyEvent.VC_SHIFT
        val ALT = NativeKeyEvent.VC_ALT
        val META = NativeKeyEvent.VC_META
        val MODIFIERS = listOf(CTRL, ALT, SHIFT, META)

        /** Right-hand modifiers map to the left ones so either side works. */
        fun normalize(code: Int): Int = when (code) {
            0x0E1D -> CTRL
            0x0036 -> SHIFT
            0x0E38 -> ALT
            0x0E5C -> META
            else -> code
        }

        /** Modifier-only defaults never type a character, so holding them is safe in every app. */
        val DEFAULT_DICTATE: List<Int> = if (OS.isMac) listOf(CTRL, ALT) else listOf(CTRL, META)
        val DEFAULT_COMMAND: List<Int> = if (OS.isMac) listOf(CTRL, ALT, META) else listOf(CTRL, META, ALT)

        fun keyName(code: Int): String = when (code) {
            CTRL -> if (OS.isMac) "Control" else "Ctrl"
            ALT -> if (OS.isMac) "Option" else "Alt"
            SHIFT -> "Shift"
            META -> when { OS.isMac -> "Cmd"; OS.isWindows -> "Win"; else -> "Super" }
            NativeKeyEvent.VC_SPACE -> "Space"
            else -> NativeKeyEvent.getKeyText(code).let { if (it.startsWith("Unknown")) "Key $code" else it }
        }

        fun label(keys: List<Int>): String = keys.joinToString(" + ") { keyName(it) }
    }
}
