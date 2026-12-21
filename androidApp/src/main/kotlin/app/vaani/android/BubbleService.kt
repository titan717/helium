package app.vaani.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.vaani.core.DictationState
import app.vaani.core.TextSink
import app.vaani.ui.VaaniTheme
import app.vaani.ui.Waveform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Foreground service that hosts the floating Vaani bubble.
 * Tap: start / stop hands-free. Press and hold: push-to-talk. Drag: move (position is remembered).
 */
class BubbleService : LifecycleService(), SavedStateRegistryOwner {
    private val savedState = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private lateinit var wm: WindowManager
    private var view: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams
    private val prefs by lazy { getSharedPreferences("vaani_ui", MODE_PRIVATE) }

    private val app get() = application as VaaniApplication

    private val sink = TextSink { text ->
        withContext(Dispatchers.Main) {
            val svc = VaaniAccessibilityService.instance
            val inserted = svc?.insert(text) ?: false
            if (!inserted) getSystemService(ClipboardManager::class.java).setPrimaryClip(sensitiveClip(text))
            inserted
        }
    }

    override fun onCreate() {
        savedState.performAttach()
        savedState.performRestore(null)
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Vaani bubble", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Vaani is ready")
            .setContentText("Tap the bubble in any app to dictate.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Hide bubble", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(NOTIF_ID, n)
    }

    private fun showBubble() {
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("bx", resources.displayMetrics.widthPixels - (72 * resources.displayMetrics.density).toInt())
            y = prefs.getInt("by", (resources.displayMetrics.heightPixels * 0.55f).toInt())
        }
        val v = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BubbleService)
            setViewTreeSavedStateRegistryOwner(this@BubbleService)
            setContent { Bubble() }
        }
        view = v
        wm.addView(v, params)
    }

    private fun moveBy(dx: Float, dy: Float) {
        val v = view ?: return
        val m = resources.displayMetrics
        params.x = (params.x + dx.toInt()).coerceIn(0, m.widthPixels - v.width.coerceAtLeast(1))
        params.y = (params.y + dy.toInt()).coerceIn(0, m.heightPixels - v.height.coerceAtLeast(1))
        runCatching { wm.updateViewLayout(v, params) }
    }

    private fun savePosition() { prefs.edit().putInt("bx", params.x).putInt("by", params.y).apply() }

    @Composable
    private fun Bubble() {
        val engine = app.controller.engine
        val st by engine.state.collectAsState()
        val settings by app.controller.repo.settings.collectAsState()
        val hostView = LocalView.current
        VaaniTheme(settings.theme) {
            val listening = st is DictationState.Listening
            val scale by animateFloatAsState(if (listening) 1.08f else 1f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
                val label = when (val s = st) {
                    is DictationState.Done -> if (s.inserted) null else "Copied. Long-press to paste"
                    is DictationState.Failed -> s.message
                    DictationState.Empty -> "Didn't catch that"
                    else -> null
                }
                AnimatedVisibility(label != null) {
                    Row {
                        Text(label.orEmpty(), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xE616181D)).padding(horizontal = 12.dp, vertical = 8.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Box(
                    Modifier.size(56.dp).scale(scale).shadow(8.dp, CircleShape).clip(CircleShape)
                        .background(if (listening) MaterialTheme.colorScheme.primary else Color(0xFF16181D))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var dragged = false
                                var startedByHold = false
                                var total = 0f
                                val wasListening = engine.isListening
                                val up = withTimeoutOrNull(350) {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val c = ev.changes.first()
                                        if (!c.pressed) return@withTimeoutOrNull c
                                        val d = c.position - c.previousPosition
                                        total += abs(d.x) + abs(d.y)
                                        if (total > viewConfiguration.touchSlop) { dragged = true; return@withTimeoutOrNull null }
                                    }
                                }
                                if (up != null && !dragged) {
                                    hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    if (wasListening) engine.stop() else engine.start(sink, handsFree = true)
                                    return@awaitEachGesture
                                }
                                if (!dragged && !wasListening && !engine.isBusy) {
                                    hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    engine.start(sink, handsFree = false); startedByHold = true
                                }
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.first()
                                    if (!c.pressed) break
                                    val d = c.position - c.previousPosition
                                    if (dragged || (!startedByHold && (abs(d.x) + abs(d.y)) > 0f)) {
                                        dragged = true
                                        moveBy(d.x, d.y)
                                        c.consume()
                                    }
                                }
                                if (dragged) savePosition()
                                if (startedByHold && engine.isListening) engine.stop()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when (val s = st) {
                        is DictationState.Listening -> Waveform(s.level, true, Color.White, Modifier.size(30.dp, 22.dp), bars = 5)
                        is DictationState.Working -> CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.5.dp)
                        is DictationState.Done -> Icon(Icons.Rounded.Check, "Done", tint = Color(0xFF7FD6A4))
                        is DictationState.Failed -> Icon(Icons.Rounded.ErrorOutline, "Error", tint = Color(0xFFFF8A80))
                        else -> Icon(Icons.Rounded.Mic, "Dictate with Vaani", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        if (app.controller.engine.isListening) app.controller.engine.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "vaani_bubble"
        private const val NOTIF_ID = 7
        const val ACTION_STOP = "app.vaani.android.STOP_BUBBLE"
    }
}
