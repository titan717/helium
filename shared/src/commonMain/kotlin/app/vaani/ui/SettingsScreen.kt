package app.vaani.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.vaani.core.GroqModels
import app.vaani.core.HistoryRetention
import app.vaani.core.HotkeyMode
import app.vaani.core.LANGUAGES
import app.vaani.core.PillPosition
import app.vaani.core.languageName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(app: AppController, pad: PaddingValues, notify: (String) -> Unit) {
    val s by app.repo.settings.collectAsState()
    val hasKey by app.repo.hasKey.collectAsState()
    val scope = rememberCoroutineScope()
    var newKey by remember { mutableStateOf("") }
    var keyMsg by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }

    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeader("*Settings*", "Everything stays on this device. ${app.platform.platformName} · v${app.platform.appVersion}") }

        item {
            Group("Groq API key") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(hasKey)
                    Spacer(Modifier.width(10.dp))
                    Text(if (hasKey) "Key saved in ${app.repo.secrets.backendName}" else "No key saved", style = MaterialTheme.typography.bodyMedium, color = He.Text)
                }
                Spacer(Modifier.height(12.dp))
                HeTextField(newKey, { newKey = it.trim(); keyMsg = null }, Modifier.fillMaxWidth(), label = if (hasKey) "Replace key" else "Paste key (gsk_…)",
                    leading = Icons.Rounded.Key, visual = PasswordVisualTransformation(), supporting = keyMsg)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Verify and save", {
                        scope.launch {
                            val p = app.groq.validateKey(newKey)
                            if (p == null) { app.repo.setApiKey(newKey); newKey = ""; keyMsg = null; notify("Key saved") } else keyMsg = p
                        }
                    }, enabled = newKey.isNotBlank())
                    if (hasKey) GhostButton("Remove key", { app.repo.setApiKey(null); notify("Key removed") })
                    GhostButton("Get a key", { app.platform.openUrl("https://console.groq.com/keys") }, icon = Icons.Rounded.OpenInNew)
                }
            }
        }

        item {
            Group("Languages") {
                Text("Tap to add or remove. With more than one, Helium auto-detects which you're speaking.", style = MaterialTheme.typography.bodySmall, color = He.Muted)
                Spacer(Modifier.height(10.dp))
                val langs = s.languages.ifEmpty { listOfNotNull(s.language) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LANGUAGES.filter { it.first != null }.forEach { (code, name) ->
                        val i = langs.indexOf(code)
                        Chip(if (i >= 0) "${i + 1}  $name" else name, i >= 0) {
                            val list = if (i >= 0) langs - code!! else langs + code!!
                            app.repo.updateSettings { it.copy(languages = list, language = if (list.size == 1) list.first() else null) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Translate into", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val target = s.translateLanguage()
                    (langs + listOf("en", "hi", "es", "fr", "de", "ja")).distinct().forEach { code ->
                        Chip(languageName(code), code == target) { app.repo.updateSettings { it.copy(translateTarget = code) } }
                    }
                }
            }
        }

        if (app.platform.isDesktop) item {
            Group("Shortcuts") {
                Text("Dictation", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                app.platform.HotkeyEditor(false)
                Spacer(Modifier.height(16.dp))
                Text("Command Mode (edit selected text by voice)", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                app.platform.HotkeyEditor(true)
                Spacer(Modifier.height(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HotkeyMode.entries.forEach { m -> Chip(m.label, s.hotkeyMode == m) { app.repo.updateSettings { it.copy(hotkeyMode = m) } } }
                }
                Spacer(Modifier.height(6.dp))
                Text(s.hotkeyMode.blurb, style = MaterialTheme.typography.bodySmall, color = He.Muted)
                Spacer(Modifier.height(16.dp))
                Text("Pill position", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillPosition.entries.forEach { p -> Chip(p.label, s.pillPosition == p) { app.repo.updateSettings { it.copy(pillPosition = p) } } }
                }
            }
        } else item {
            var bubble by remember { mutableStateOf(app.platform.bubbleEnabled()) }
            var size by remember(s.bubbleSize) { mutableFloatStateOf(s.bubbleSize) }
            var opacity by remember(s.bubbleOpacity) { mutableFloatStateOf(s.bubbleOpacity) }
            Group("Bubble") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                        HeliumOrb(Modifier.size((56 * size).dp).let { m -> m }, bars = true)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        ToggleRow("Show the bubble", "Tap to dictate, long-press for Assistant and Translate.", bubble) { bubble = it; app.platform.setBubbleEnabled(it) }
                    }
                }
                SliderRow("Size", "${(size * 100).roundToInt()}%", size, 0.7f..1.4f, { size = it }) { app.repo.updateSettings { it.copy(bubbleSize = size) } }
                SliderRow("Opacity", "${(opacity * 100).roundToInt()}%", opacity, 0.2f..1f, { opacity = it }) { app.repo.updateSettings { it.copy(bubbleOpacity = opacity) } }
                ToggleRow("Always visible", "Keep the bubble on screen even when no text box is focused.", s.bubbleAlwaysVisible) { v -> app.repo.updateSettings { it.copy(bubbleAlwaysVisible = v) } }
                ToggleRow("Shrink when idle", "Gets smaller after a few seconds without use.", s.bubbleShrinkIdle) { v -> app.repo.updateSettings { it.copy(bubbleShrinkIdle = v) } }
                ToggleRow("Shrink to a dot", "When idle, collapse all the way to a small dot at the screen edge.", s.bubbleDot) { v -> app.repo.updateSettings { it.copy(bubbleDot = v) } }
                ToggleRow("Small in search fields", "Stay out of the way in search bars and URL fields.", s.bubbleShrinkSearch) { v -> app.repo.updateSettings { it.copy(bubbleShrinkSearch = v) } }
            }
        }

        if (app.platform.permissions.isNotEmpty()) item {
            Group("Permissions") {
                app.platform.permissions.forEach { p ->
                    val ok = remember(tick) { p.isGranted() }
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(ok, if (!ok && p.optional) He.Warn else null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall, color = He.Text)
                            Text(p.why, style = MaterialTheme.typography.bodySmall, color = He.Muted)
                        }
                        if (!ok) { Spacer(Modifier.width(8.dp)); GhostButton(p.actionLabel, p.request) }
                    }
                }
            }
        }

        item {
            Group("Models") {
                Text("Speech to text", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroqModels.STT_CHOICES.forEach { m -> Chip(m, s.sttModel == m) { app.repo.updateSettings { it.copy(sttModel = m) } } }
                }
                Spacer(Modifier.height(6.dp))
                Text("Turbo is fastest. v3 is a little more accurate for accents and rare languages.", style = MaterialTheme.typography.bodySmall, color = He.Muted)
                Spacer(Modifier.height(16.dp))
                Text("Writing model", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroqModels.LLM_CHOICES.forEach { m -> Chip(m, s.llmModel == m) { app.repo.updateSettings { it.copy(llmModel = m) } } }
                }
                Spacer(Modifier.height(6.dp))
                Text("Used for cleanup, Assistant and Translate. If a model is busy or retired, Helium falls back automatically.", style = MaterialTheme.typography.bodySmall, color = He.Muted)
            }
        }

        item {
            Group("Behaviour") {
                ToggleRow("Sound cues", "A soft tick when recording starts and stops.", s.playSounds) { v -> app.repo.updateSettings { it.copy(playSounds = v) } }
                ToggleRow("Reduce motion", "Turn off tilt, orbit and breathing animations.", s.reduceMotion) { v -> app.repo.updateSettings { it.copy(reduceMotion = v) } }
                if (app.platform.isDesktop) {
                    ToggleRow("Restore clipboard after pasting", "Helium pastes through the clipboard, then puts your previous clipboard back.", s.restoreClipboard) { v -> app.repo.updateSettings { it.copy(restoreClipboard = v) } }
                }
                if (app.platform.supportsLaunchAtLogin()) {
                    ToggleRow("Launch at login", "Start Helium quietly in the tray when you sign in.", s.launchAtLogin) { v ->
                        app.repo.updateSettings { it.copy(launchAtLogin = v) }; app.platform.setLaunchAtLogin(v)
                    }
                }
            }
        }

        item {
            Group("Privacy and data") {
                Text("History", style = MaterialTheme.typography.titleSmall, color = He.Text)
                Spacer(Modifier.height(8.dp))
                HistoryRetention.entries.forEach { r ->
                    OptionCard(r.label, r.blurb, s.historyRetention == r, { app.repo.setRetention(r) }, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                ToggleRow("Keep audio of failed dictations", "So you can retry after a network error. Deleted after a successful retry.", s.keepFailedAudio) { v -> app.repo.updateSettings { it.copy(keepFailedAudio = v) } }
                Spacer(Modifier.height(8.dp))
                Text("Data folder: ${app.repo.fileLocation}", style = MaterialTheme.typography.bodySmall, color = He.Faint)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Export data", { app.platform.exportText("helium-export.json", app.repo.exportAll())?.let { notify("Exported to $it") } })
                    GhostButton("Import", {
                        val t = app.platform.importText()
                        if (t != null) runCatching { app.repo.importAll(t) }.onSuccess { notify("Imported") }.onFailure { notify("That file couldn't be imported") }
                    })
                    GhostButton("Delete all history", { app.repo.clearHistory(); notify("History deleted") })
                }
                Spacer(Modifier.height(12.dp))
                Text("No analytics, no telemetry, no Helium servers. Audio and text go only to api.groq.com under your account and Groq's privacy policy.",
                    style = MaterialTheme.typography.bodySmall, color = He.Muted)
            }
        }

        item {
            Group("About") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeliumOrb(Modifier.size(44.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Helium ${app.platform.appVersion}", style = MaterialTheme.typography.titleMedium, color = He.Text)
                        Text("Lighter than typing.", style = MaterialTheme.typography.bodySmall, color = He.Muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Website", { app.platform.openUrl(WEBSITE) })
                    GhostButton("Source", { app.platform.openUrl("https://github.com/titan717/helium") })
                    GhostButton("Replay onboarding", { app.repo.updateSettings { it.copy(onboarded = false) } })
                }
                Spacer(Modifier.height(10.dp))
                Text("Copyright © 2026 Helium contributors. Source available for review.", style = MaterialTheme.typography.bodySmall, color = He.Faint)
            }
        }
    }
}

const val WEBSITE = "https://vaani-types.vercel.app"

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = He.Text)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

