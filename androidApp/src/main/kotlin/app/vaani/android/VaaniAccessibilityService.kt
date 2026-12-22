package app.vaani.android

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.vaani.core.TextRules

/** Where the user's cursor is: which app, and what kind of field. Never the field's text. */
data class FieldFocus(val packageName: String, val search: Boolean)

/**
 * Inserts dictated text into the focused editable field. From focus events it only notes whether an
 * editable, non-password field is focused and which app owns it, so the bubble can appear there.
 * It never reads or stores the text on screen.
 */
class VaaniAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this; refresh(null) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> refresh(event)
        }
    }
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; focus.value = null; super.onDestroy() }

    private fun refresh(event: AccessibilityEvent?) {
        val node = runCatching {
            event?.source?.takeIf { event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED && it.isEditable }
                ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull()
        val pkg = node?.packageName?.toString()
        focus.value = if (node == null || !node.isEditable || node.isPassword || pkg == null || pkg == packageName) null
        else FieldFocus(pkg, isSearch(node))
    }

    private fun isSearch(n: AccessibilityNodeInfo): Boolean {
        val id = n.viewIdResourceName.orEmpty().lowercase()
        val cls = n.className?.toString().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString().orEmpty().lowercase() else ""
        return "search" in id || "query" in id || "Search" in cls || hint.startsWith("search")
    }

    private fun focusedEditable(): AccessibilityNodeInfo? {
        val n = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        return n?.takeIf { it.isEditable && !it.isPassword }
    }

    /** Returns true when the text was inserted into a field. */
    fun insert(text: String): Boolean {
        val node = focusedEditable() ?: return false
        if (node.packageName == packageName) return false
        val showingHint = Build.VERSION.SDK_INT >= 26 && node.isShowingHintText
        val current = if (showingHint) "" else node.text?.toString().orEmpty()
        var s = node.textSelectionStart; var e = node.textSelectionEnd
        if (s < 0 || e < 0 || s > current.length || e > current.length) { s = current.length; e = current.length }
        if (s > e) { val t = s; s = e; e = t }
        val before = current.substring(0, s)
        val insertion = TextRules.smartJoin(before, text)
        val updated = before + insertion + current.substring(e)
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
        })
        if (ok) {
            val caret = before.length + insertion.length
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
            })
            return true
        }
        // Some custom editors reject SET_TEXT; paste instead.
        // Mark the clip sensitive (hidden from clipboard previews) and restore the user's clipboard afterwards.
        val cm = getSystemService(ClipboardManager::class.java)
        val previous = runCatching { cm.primaryClip }.getOrNull()
        cm.setPrimaryClip(sensitiveClip(insertion))
        val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        android.os.Handler(mainLooper).postDelayed({
            runCatching { if (previous != null) cm.setPrimaryClip(previous) else cm.clearPrimaryClip() }
        }, 600)
        return pasted
    }

    companion object {
        @Volatile var instance: VaaniAccessibilityService? = null
            private set
        /** The focused text field, or null when no editable, non-password field has focus. */
        val focus = kotlinx.coroutines.flow.MutableStateFlow<FieldFocus?>(null)
    }
}
