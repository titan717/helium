package app.vaani.android

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.vaani.core.TextRules

/**
 * Inserts dictated text into the focused editable field. It ignores all accessibility events
 * and only queries the focused node when the user finishes a dictation.
 */
class VaaniAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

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
    }
}
