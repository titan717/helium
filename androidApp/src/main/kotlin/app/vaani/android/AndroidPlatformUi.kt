package app.vaani.android

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.vaani.core.Repository
import app.vaani.ui.PermissionStep
import app.vaani.ui.PlatformUi
import java.io.File

class AndroidPlatformUi(private val ctx: Context, private val repo: Repository) : PlatformUi {
    private var activity: Activity? = null
    private var requestPerm: (String) -> Unit = {}
    private val prefs = ctx.getSharedPreferences("vaani_ui", Context.MODE_PRIVATE)

    fun attach(a: Activity, request: (String) -> Unit) { activity = a; requestPerm = request }
    fun detach(a: Activity) { if (activity === a) { activity = null; requestPerm = {} } }

    override val isDesktop = false
    override val platformName = "Android"
    override val appVersion: String = BuildConfig.VERSION_NAME

    private fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    private fun openSettings(intent: Intent) {
        val a = activity
        runCatching { (a ?: ctx).startActivity(intent.apply { if (a == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
    }

    override val permissions: List<PermissionStep> = buildList {
        add(PermissionStep("mic", "Microphone", "Helium listens only while the orb is lit. Audio goes straight to Groq with your key and is never stored.",
            "Allow", isGranted = { has(Manifest.permission.RECORD_AUDIO) }, request = { requestPerm(Manifest.permission.RECORD_AUDIO) }))
        add(PermissionStep("overlay", "Display over other apps", "Lets the Helium bubble float next to the text box you're typing in, in any app.",
            "Open settings", isGranted = { Settings.canDrawOverlays(ctx) },
            request = { openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }))
        add(PermissionStep("a11y", "Helium typing (Accessibility)",
            "Types your words into the focused text box and shows the bubble only there. It skips password fields and never reads what's on your screen. On Android 13+, if the switch is greyed out: App info → ⋮ → Allow restricted settings.",
            "Open settings", isGranted = { accessibilityEnabled() },
            request = { openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }))
        if (Build.VERSION.SDK_INT >= 33) add(PermissionStep("notif", "Notifications", "Shows the quiet \"Helium is ready\" notification that keeps the bubble alive.",
            "Allow", isGranted = { has(Manifest.permission.POST_NOTIFICATIONS) }, request = { requestPerm(Manifest.permission.POST_NOTIFICATIONS) }, optional = true))
        add(PermissionStep("battery", "Run in the background", "Stops Android from putting the bubble to sleep, so it's there the moment you tap a text box.",
            "Allow", isGranted = { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) },
            request = { openSettings(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }, optional = true))
    }

    fun accessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, VaaniAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    override fun openUrl(url: String) {
        if (!url.startsWith("https://")) return
        openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    override fun copyToClipboard(text: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Helium", text))
    }

    override fun bubbleEnabled(): Boolean = prefs.getBoolean("bubble", true)
    override fun setBubbleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("bubble", enabled).apply()
        if (enabled) ensureBubble() else ctx.stopService(Intent(ctx, BubbleService::class.java))
    }

    fun ensureBubble() {
        if (!bubbleEnabled() || !Settings.canDrawOverlays(ctx) || !has(Manifest.permission.RECORD_AUDIO)) return
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, BubbleService::class.java)) }
    }

    override fun onOnboarded() = ensureBubble()

    override fun exportText(fileName: String, content: String): String? {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val f = File(dir, fileName); f.writeText(content)
        copyToClipboard(content)
        return "${f.absolutePath} (also copied to clipboard)"
    }

    override fun importText(): String? {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.takeIf { it.length < 5_000_000 }
    }
}
