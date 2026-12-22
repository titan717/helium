package app.vaani.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.vaani.core.DictationState
import app.vaani.core.TextSink
import app.vaani.core.VoiceIntent
import app.vaani.ui.He
import app.vaani.ui.HeliumOrb
import app.vaani.ui.HeliumTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Foreground service hosting the floating Helium orb.
 * Shows while a text field is focused (or always, if the user chooses).
 * Tap: start / stop dictation. Long-press: Assistant, Translate, Settings. Drag: move; it snaps to the nearest edge.
 */
class BubbleService : LifecycleService(), SavedStateRegistryOwner {
    private val savedState = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private lateinit var wm: WindowManager
    private var view: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams
    private val prefs by lazy { getSharedPreferences("vaani_ui", MODE_PRIVATE) }
    private val app get() = application as VaaniApplication

    private var menuOpen by mutableStateOf(false)

    private val sink = TextSink { text ->
        withContext(Dispatchers.Main) {
            val inserted = VaaniAccessibilityService.instance?.insert(text) ?: false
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
        // Show the orb only where it's useful: a focused text field, an active dictation, or "always visible".
        lifecycleScope.launch {
            combine(VaaniAccessibilityService.focus, app.controller.engine.state, app.controller.repo.settings) { f, st, s ->
                s.bubbleAlwaysVisible || f != null || st !is DictationState.Idle
            }.collect { show ->
                if (!show) menuOpen = false
                view?.visibility = if (show) View.VISIBLE else View.GONE
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Helium bubble", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Helium is ready")
            .setContentText("Tap a text box, then tap the orb to talk.")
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
            x = prefs.getInt("bx", resources.displayMetrics.widthPixels - (80 * resources.displayMetrics.density).toInt())
            y = prefs.getInt("by", (resources.displayMetrics.heightPixels * 0.55f).toInt())
        }
        val v = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BubbleService)
            setViewTreeSavedStateRegistryOwner(this@BubbleService)
            setContent { Bubble() }
            visibility = View.GONE
        }
        view = v
        wm.addView(v, params)
    }

    private fun moveBy(dx: Float, dy: Float) {
        val v = view ?: return
        val m = resources.displayMetrics
        params.x = (params.x + dx.toInt()).coerceIn(0, (m.widthPixels - v.width).coerceAtLeast(0))
        params.y = (params.y + dy.toInt()).coerceIn(0, (m.heightPixels - v.height).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(v, params) }
    }

    /** Release: glide to the nearest screen edge so the orb never covers the middle of a conversation. */
    private fun snapToEdge() {
        val v = view ?: return
        val w = resources.displayMetrics.widthPixels
        val target = if (params.x + v.width / 2 < w / 2) 0 else (w - v.width).coerceAtLeast(0)
        lifecycleScope.launch {
            val start = params.x
            for (i in 1..10) {
                val t = i / 10f; val e = 1 - (1 - t) * (1 - t) * (1 - t)
                params.x = (start + (target - start) * e).toInt()
                runCatching { wm.updateViewLayout(v, params) }
                delay(16)
            }
            prefs.edit().putInt("bx", params.x).putInt("by", params.y).apply()
        }
    }

    private fun startIntent(intent: VoiceIntent?) {
        menuOpen = false
        val engine = app.controller.engine
        if (engine.isBusy || engine.isListening) return
        engine.start(sink, handsFree = true, voiceIntent = intent, hint = VaaniAccessibilityService.focus.value?.packageName)
    }

    private fun openSettings() {
        menuOpen = false
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab", "settings"))
    }

    @Composable
    private fun Bubble() {
        val engine = app.controller.engine
        val repo = app.controller.repo
        val st by engine.state.collectAsState()
        val settings by repo.settings.collectAsState()
        val focus by VaaniAccessibilityService.focus.collectAsState()
        val hostView = LocalView.current
        HeliumTheme(settings.theme, settings.reduceMotion) {
            val listening = st is DictationState.Listening
            val idle = st is DictationState.Idle
            val search = focus?.search == true && settings.bubbleShrinkSearch
            val base = 56f * settings.bubbleSize.coerceIn(0.6f, 1.4f)
            val sizeDp = when {
                !idle || menuOpen -> base
                settings.bubbleDot -> 20f
                search -> base * 0.7f
                settings.bubbleShrinkIdle -> base * 0.82f
                else -> base
            }
            val size by animateDpAsState(sizeDp.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
            val alpha by animateFloatAsState(if (idle && !menuOpen) settings.bubbleOpacity.coerceIn(0.2f, 1f) else 1f)
            val press by animateFloatAsState(if (listening) 1.06f else 1f, spring(Spring.DampingRatioMediumBouncy))

            var showHint by remember { mutableStateOf(false) }
            LaunchedEffect(focus != null, settings.bubbleHintSeen) {
                showHint = focus != null && !settings.bubbleHintSeen
                if (showHint) { delay(6000); showHint = false; repo.updateSettings { it.copy(bubbleHintSeen = true) } }
            }
            LaunchedEffect(menuOpen) { if (menuOpen) { delay(5000); menuOpen = false } }

            val label = when (val s = st) {
                is DictationState.Done -> if (s.inserted) null else "Copied. Long-press the field to paste"
                is DictationState.Failed -> s.message
                DictationState.Empty -> "Didn't catch that"
                is DictationState.Listening -> when (s.intent) {
                    VoiceIntent.Assistant -> "Ask anything"
                    VoiceIntent.Translate -> "Translating to ${app.controller.repo.settings.value.translateLanguage()}"
                    else -> null
                }
                else -> if (showHint && idle) "Say something!" else null
            }

            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(6.dp)) {
                AnimatedVisibility(menuOpen, enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                        MenuPill(Icons.Rounded.AutoAwesome, "Assistant") { startIntent(VoiceIntent.Assistant) }
                        MenuPill(Icons.Rounded.Translate, "Translate") { startIntent(VoiceIntent.Translate) }
                        MenuPill(Icons.Rounded.Settings, "Settings") { openSettings() }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(label != null, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut()) {
                        Row {
                            Text(label.orEmpty(), color = He.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(50)).background(He.Raised)
                                    .border(1.dp, He.LineStrong, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 9.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                    Box(
                        Modifier.size(size).scale(press).alpha(alpha)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var dragged = false
                                    var total = 0f
                                    // Up within the long-press window without moving = tap.
                                    val up = withTimeoutOrNull(450) {
                                        while (true) {
                                            val c = awaitPointerEvent().changes.first()
                                            if (!c.pressed) return@withTimeoutOrNull c
                                            val d = c.position - c.previousPosition
                                            total += abs(d.x) + abs(d.y)
                                            if (total > viewConfiguration.touchSlop) { dragged = true; return@withTimeoutOrNull null }
                                        }
                                        @Suppress("UNREACHABLE_CODE") null
                                    }
                                    if (up != null && !dragged) {
                                        hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        if (!settings.bubbleHintSeen) repo.updateSettings { it.copy(bubbleHintSeen = true) }
                                        when {
                                            menuOpen -> menuOpen = false
                                            engine.isListening -> engine.stop()
                                            else -> startIntent(null)
                                        }
                                        return@awaitEachGesture
                                    }
                                    if (!dragged) {
                                        hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        if (!engine.isListening) menuOpen = !menuOpen
                                    }
                                    while (true) {
                                        val c = awaitPointerEvent().changes.first()
                                        if (!c.pressed) break
                                        val d = c.position - c.previousPosition
                                        if (dragged || abs(d.x) + abs(d.y) > 2f) {
                                            if (!dragged) menuOpen = false
                                            dragged = true
                                            moveBy(d.x, d.y); c.consume()
                                        }
                                    }
                                    if (dragged) snapToEdge()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val level = (st as? DictationState.Listening)?.level ?: 0f
                        HeliumOrb(Modifier.size(size), level = level, active = listening, working = st is DictationState.Working,
                            bars = !(settings.bubbleDot && idle && !menuOpen))
                        when (st) {
                            is DictationState.Done -> if ((st as DictationState.Done).inserted) Icon(Icons.Rounded.Check, "Done", tint = Color.White, modifier = Modifier.size(size * 0.4f))
                            is DictationState.Failed -> Icon(Icons.Rounded.ErrorOutline, "Error", tint = Color.White, modifier = Modifier.size(size * 0.4f))
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun MenuPill(icon: ImageVector, text: String, onClick: () -> Unit) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(He.Raised).border(1.dp, He.LineStrong, RoundedCornerShape(50))
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = He.AccentSoft, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = He.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
