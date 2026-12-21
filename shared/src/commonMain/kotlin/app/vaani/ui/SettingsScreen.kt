package app.vaani.ui

import app.vaani.core.HotkeyMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.vaani.core.GroqModels
import app.vaani.core.PillPosition
import app.vaani.core.ThemePref
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        item { PageHeader("Settings", "Everything stays on this device. ${app.platform.platformName} · v${app.platform.appVersion}") }

        item {
            Group("Groq API key") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(hasKey)
                    Spacer(Modifier.width(8.dp))
                    Text(if (hasKey) "Key saved in ${app.repo.secrets.backendName}" else "No key saved", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(newKey, { newKey = it.trim(); keyMsg = null }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(12.dp), visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Key, null) }, label = { Text(if (hasKey) "Replace key" else "Paste key (gsk_…)") },
                    supportingText = keyMsg?.let { { Text(it) } })
                Spacer(Modifier.height(8.dp))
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

        if (app.platform.isDesktop) item {
            Group("Shortcuts") {
                Text("Dictation", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                app.platform.HotkeyEditor(false)
                Spacer(Modifier.height(14.dp))
                Text("Command Mode (edit selected text by voice)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                app.platform.HotkeyEditor(true)
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HotkeyMode.entries.forEach { m -> Chip(m.label, s.hotkeyMode == m) { app.repo.updateSettings { it.copy(hotkeyMode = m) } } }
                }
                Spacer(Modifier.height(6.dp))
                Text(s.hotkeyMode.blurb, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                Spacer(Modifier.height(14.dp))
                Text("Pill position", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillPosition.entries.forEach { p -> Chip(p.label, s.pillPosition == p) { app.repo.updateSettings { it.copy(pillPosition = p) } } }
                }
            }
        } else item {
            var bubble by remember { mutableStateOf(app.platform.bubbleEnabled()) }
            Group("Floating bubble") {
                Toggle("Show the Vaani bubble while typing", "Tap to dictate into the focused field. Hold for push-to-talk.", bubble) { bubble = it; app.platform.setBubbleEnabled(it) }
            }
        }

        if (app.platform.permissions.isNotEmpty()) item {
            Group("Permissions") {
                app.platform.permissions.forEach { p ->
                    val ok = remember(tick) { p.isGranted() }
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(ok)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall)
                            Text(p.why, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                        }
                        if (!ok) GhostButton(p.actionLabel, p.request)
                    }
                }
            }
        }

        item {
            Group("Models") {
                Text("Speech to text", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroqModels.STT_CHOICES.forEach { m -> Chip(m, s.sttModel == m) { app.repo.updateSettings { it.copy(sttModel = m) } } }
                }
                Spacer(Modifier.height(4.dp))
                Text("Turbo is fastest. v3 is slightly more accurate for accents and rare languages.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                Spacer(Modifier.height(14.dp))
                Text("Cleanup model", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroqModels.LLM_CHOICES.forEach { m -> Chip(m, s.llmModel == m) { app.repo.updateSettings { it.copy(llmModel = m) } } }
                }
                Spacer(Modifier.height(4.dp))
                Text("If a model is busy or retired, Vaani falls back automatically.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
            }
        }

        item {
            Group("Behaviour") {
                Toggle("Sound cues", "A soft tick when recording starts and stops.", s.playSounds) { v -> app.repo.updateSettings { it.copy(playSounds = v) } }
                if (app.platform.isDesktop) {
                    Toggle("Restore clipboard after pasting", "Vaani pastes through the clipboard, then puts your previous clipboard back.", s.restoreClipboard) { v -> app.repo.updateSettings { it.copy(restoreClipboard = v) } }
                }
                if (app.platform.supportsLaunchAtLogin()) {
                    Toggle("Launch at login", "Start Vaani quietly in the tray when you sign in.", s.launchAtLogin) { v ->
                        app.repo.updateSettings { it.copy(launchAtLogin = v) }; app.platform.setLaunchAtLogin(v)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Appearance", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePref.entries.forEach { t -> Chip(t.label, s.theme == t) { app.repo.updateSettings { it.copy(theme = t) } } }
                }
            }
        }

        item {
            Group("Privacy and data") {
                Toggle("Save history", "Keep a searchable log of dictations on this device.", s.saveHistory) { v -> app.repo.updateSettings { it.copy(saveHistory = v) } }
                Toggle("Keep audio of failed dictations", "So you can retry after a network error. Deleted after a successful retry.", s.keepFailedAudio) { v -> app.repo.updateSettings { it.copy(keepFailedAudio = v) } }
                Spacer(Modifier.height(8.dp))
                Text("Data folder: ${app.repo.fileLocation}", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Export data", { app.platform.exportText("vaani-export.json", app.repo.exportAll())?.let { notify("Exported to $it") } })
                    GhostButton("Import", {
                        val t = app.platform.importText()
                        if (t != null) runCatching { app.repo.importAll(t) }.onSuccess { notify("Imported") }.onFailure { notify("That file couldn't be imported") }
                    })
                    GhostButton("Delete all history", { app.repo.clearHistory(); notify("History deleted") })
                }
                Spacer(Modifier.height(10.dp))
                Text("No analytics, no telemetry, no Vaani servers. Audio and text go only to api.groq.com under your account and Groq's privacy policy.",
                    style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
            }
        }

        item {
            Group("About") {
                Text("Vaani ${app.platform.appVersion}", style = MaterialTheme.typography.titleSmall)
                Text("Copyright © 2026 Vaani contributors. All rights reserved. Source available for review.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Website", { app.platform.openUrl("https://vaani-types.vercel.app") })
                    GhostButton("Source", { app.platform.openUrl("https://github.com/titan717/vaani") })
                    GhostButton("Replay onboarding", { app.repo.updateSettings { it.copy(onboarded = false) } })
                }
            }
        }
        item { HorizontalDivider(color = LocalExtra.current.line) }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun Toggle(title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(value, onChange)
    }
}
