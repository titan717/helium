package app.vaani.ui

import app.vaani.core.HotkeyMode
import app.vaani.core.LANGUAGES
import app.vaani.core.CleanupMode
import app.vaani.core.TextRules
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.vaani.core.DictationState
import app.vaani.core.TextSink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Step { Welcome, Key, Permissions, Trigger, Style, Practice, Ready }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Onboarding(app: AppController) {
    val steps = remember { Step.entries.filter { it != Step.Permissions || app.platform.permissions.isNotEmpty() } }
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]
    val next = { if (index < steps.lastIndex) index++ }
    val back = { if (index > 0) index-- }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Progress
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (index > 0 && step != Step.Ready) {
                    IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                } else Spacer(Modifier.size(48.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.forEachIndexed { i, _ ->
                        Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (i <= index) MaterialTheme.colorScheme.primary else LocalExtra.current.line))
                    }
                }
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.height(12.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = { (slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(160))) },
                modifier = Modifier.weight(1f),
            ) { s ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 16.dp, bottom = 24.dp)) {
                        when (s) {
                            Step.Welcome -> Welcome(app, next)
                            Step.Key -> KeyStep(app, next)
                            Step.Permissions -> PermissionsStep(app, next)
                            Step.Trigger -> TriggerStep(app, next)
                            Step.Style -> StyleStep(app, next)
                            Step.Practice -> PracticeStep(app, next)
                            Step.Ready -> ReadyStep(app)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(10.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome(app: AppController, next: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.secondary), contentAlignment = Alignment.Center) {
        Waveform(0f, false, MaterialTheme.colorScheme.primary, Modifier.width(36.dp).height(24.dp), bars = 5)
    }
    Spacer(Modifier.height(28.dp))
    Text("Speak.", style = MaterialTheme.typography.displaySmall)
    Text("Vaani types.", style = MaterialTheme.typography.displaySmall.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(16.dp))
    Text(
        "Talk naturally in any app. Vaani removes the ums, fixes punctuation, applies your corrections and puts clean text where your cursor is.",
        style = MaterialTheme.typography.bodyLarge, color = LocalExtra.current.muted,
    )
    Spacer(Modifier.height(28.dp))
    val points = listOf(
        Triple(Icons.Rounded.Bolt, "About 4x faster than typing", "Most people speak around 150 words a minute and type about 40."),
        Triple(Icons.Rounded.AutoAwesome, "Writing, not a raw transcript", "Fillers and false starts are removed, lists are formatted and \"actually, 6pm\" is applied."),
        Triple(Icons.Rounded.Lock, "Your key, your data", "No Vaani account or server. Audio goes straight to Groq with your own key; history stays on this device."),
    )
    points.forEach { (icon, t, b) ->
        Row(Modifier.padding(vertical = 8.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column { Text(t, style = MaterialTheme.typography.titleSmall); Text(b, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted) }
        }
    }
    Spacer(Modifier.height(28.dp))
    PrimaryButton("Get started", next, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.ArrowForward)
    Spacer(Modifier.height(10.dp))
    Text("Takes about two minutes. Free and source-available.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted,
        modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun KeyStep(app: AppController, next: () -> Unit) {
    val hasKey by app.repo.hasKey.collectAsState()
    var key by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Eyebrow("Step 1 · Connect Groq")
    Text("Add your free Groq key", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(10.dp))
    Text("Vaani uses Groq's Whisper for speech and a fast language model for cleanup. Groq's free tier is plenty for daily dictation, and you pay Groq directly if you ever need more.",
        style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
    Spacer(Modifier.height(20.dp))
    Card {
        listOf(
            "Open console.groq.com/keys and sign in (Google works).",
            "Click Create API Key, name it \"Vaani\" and copy it.",
            "Paste it below. It starts with gsk_.",
        ).forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.width(12.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(8.dp))
        GhostButton("Open Groq console", { app.platform.openUrl("https://console.groq.com/keys") }, icon = Icons.Rounded.OpenInNew)
    }
    Spacer(Modifier.height(18.dp))
    OutlinedTextField(
        value = key, onValueChange = { key = it.trim(); error = null },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(if (hasKey) "Key saved. Paste a new one to replace it" else "Groq API key") },
        placeholder = { Text("gsk_…") },
        leadingIcon = { Icon(Icons.Rounded.Key, null) },
        trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide" else "Show") } },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        isError = error != null,
        supportingText = { Text(error ?: "Stored in ${app.repo.secrets.backendName}. Never sent anywhere except api.groq.com.") },
        shape = RoundedCornerShape(12.dp),
    )
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PrimaryButton(if (checking) "Checking…" else "Verify and continue", {
            if (key.isEmpty() && hasKey) { next(); return@PrimaryButton }
            checking = true
            scope.launch {
                val problem = app.groq.validateKey(key)
                checking = false
                if (problem == null) { app.repo.setApiKey(key); next() } else error = problem
            }
        }, enabled = !checking && (key.isNotEmpty() || hasKey))
        if (checking) { Spacer(Modifier.width(12.dp)); CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
    }
}

@Composable
private fun PermissionsStep(app: AppController, next: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    Eyebrow("Step 2 · Permissions")
    Text("Let Vaani hear you and type for you", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(10.dp))
    Text("Grant these once. Vaani only listens while you hold the shortcut or tap the bubble.", style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
    Spacer(Modifier.height(20.dp))
    val perms = app.platform.permissions
    perms.forEach { p ->
        val granted = remember(tick) { p.isGranted() }
        Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (granted) LocalExtra.current.success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    if (granted) Icon(Icons.Rounded.Check, null, tint = LocalExtra.current.success, modifier = Modifier.size(18.dp))
                    else Text("•", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.title + if (p.optional) "  (optional)" else "", style = MaterialTheme.typography.titleSmall)
                    Text(p.why, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                }
                Spacer(Modifier.width(12.dp))
                if (granted) Text("Granted", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.success)
                else GhostButton(p.actionLabel, { p.request(); tick++ })
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    val allRequired = remember(tick) { perms.filter { !it.optional }.all { it.isGranted() } }
    PrimaryButton(if (allRequired) "Continue" else "Continue anyway", next, Modifier.fillMaxWidth())
    if (!allRequired) {
        Spacer(Modifier.height(8.dp))
        Text("You can grant missing permissions later in Settings.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
    }
}

@Composable
private fun TriggerStep(app: AppController, next: () -> Unit) {
    if (app.platform.isDesktop) {
        val settings by app.repo.settings.collectAsState()
        Eyebrow("Step 3 · Your shortcut")
        Text("One shortcut, every app", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        Text("Hold it and talk, then let go to insert. Or tap it once for hands-free dictation and tap again to stop.", style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth()) {
            SectionTitle("Dictation shortcut")
            Spacer(Modifier.height(12.dp))
            app.platform.HotkeyEditor(command = false)
            Spacer(Modifier.height(18.dp))
            SectionTitle("Command Mode shortcut", "Select text, press this, say what to change and press it again: \"make this friendlier\", \"translate to Hindi\".")
            Spacer(Modifier.height(12.dp))
            app.platform.HotkeyEditor(command = true)
        }
        Spacer(Modifier.height(14.dp))
        Text("Shortcut behaviour", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        HotkeyMode.entries.forEach { m ->
            OptionCard(m.label, m.blurb, settings.hotkeyMode == m, { app.repo.updateSettings { it.copy(hotkeyMode = m) } }, Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }
    } else {
        var on by remember { mutableStateOf(app.platform.bubbleEnabled()) }
        Eyebrow("Step 3 · The bubble")
        Text("A bubble that floats over every app", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        Text("When a text field is focused, tap the Vaani bubble to start, and tap again to insert. Hold it for push-to-talk. Drag it anywhere; it remembers the spot.",
            style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Show the Vaani bubble", style = MaterialTheme.typography.titleSmall)
                    Text("Appears only while you're typing. A silent notification keeps it alive.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                }
                Switch(on, { on = it; app.platform.setBubbleEnabled(it) })
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleStep(app: AppController, next: () -> Unit) {
    val settings by app.repo.settings.collectAsState()
    Eyebrow("Step 4 · Your style")
    Text("How polished should it be?", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(18.dp))
    val examples = mapOf(
        CleanupMode.Raw to "Um, so the meeting is at 5, actually no 6pm.",
        CleanupMode.Clean to "So the meeting is at 6pm.",
        CleanupMode.Polished to "The meeting is at 6 p.m.",
    )
    CleanupMode.entries.forEach { m ->
        OptionCard(m.label, m.blurb, settings.cleanupMode == m, { app.repo.updateSettings { it.copy(cleanupMode = m) } }, Modifier.fillMaxWidth().padding(vertical = 5.dp), example = examples[m])
    }
    Spacer(Modifier.height(18.dp))
    Text("Language", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LANGUAGES.take(12).forEach { (code, name) ->
            Chip(name, settings.language == code) { app.repo.updateSettings { it.copy(language = code) } }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("More languages are in Settings. Auto-detect handles mixed speech like Hinglish.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

@Composable
private fun PracticeStep(app: AppController, next: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val state by app.engine.state.collectAsState()
    val sink = remember { TextSink { t -> text = (text + TextRules.smartJoin(text, t)); true } }
    val listening = state is DictationState.Listening
    Eyebrow("Step 5 · Try it")
    Text("Say something messy", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(10.dp))
    Text("Read this out loud, ums and all:", style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
    Spacer(Modifier.height(10.dp))
    Text("\"Um, so can we move the call to Thursday at 5, actually no, 6pm? And I need milk, eggs and bread.\"",
        style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)).padding(16.dp))
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp), label = { Text("Your text appears here") }, shape = RoundedCornerShape(12.dp))
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton(
            onClick = { if (listening) app.engine.stop() else app.engine.start(sink, handsFree = true) },
            modifier = Modifier.size(60.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
        ) { Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, if (listening) "Stop" else "Start", Modifier.size(28.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when (val s = state) {
                    is DictationState.Listening -> "Listening… tap to finish"
                    is DictationState.Working -> s.stage + "…"
                    is DictationState.Done -> "Done in a blink. Notice what changed?"
                    is DictationState.Failed -> s.message
                    DictationState.Empty -> "Didn't catch that. Try again a little louder."
                    DictationState.Idle -> "Tap the mic and read the sentence"
                }, style = MaterialTheme.typography.titleSmall,
            )
            val hk = app.platform.hotkeyLabel()
            if (hk != null) Text("Or press $hk anywhere.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        }
        if (listening) Waveform((state as DictationState.Listening).level, true, MaterialTheme.colorScheme.primary, Modifier.width(80.dp).height(28.dp))
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton(if (text.isBlank()) "Skip for now" else "Looks good", next, Modifier.fillMaxWidth())
}

@Composable
private fun ReadyStep(app: AppController) {
    Spacer(Modifier.height(24.dp))
    Box(Modifier.size(64.dp).clip(CircleShape).background(LocalExtra.current.success.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, null, tint = LocalExtra.current.success, modifier = Modifier.size(32.dp))
    }
    Spacer(Modifier.height(24.dp))
    Text("You're ready.", style = MaterialTheme.typography.displaySmall)
    Spacer(Modifier.height(12.dp))
    val hk = app.platform.hotkeyLabel()
    Text(
        if (hk != null) "Click into any text box, hold $hk and talk. Vaani lives in your menu bar or system tray."
        else "Open any app, focus a text box and tap the Vaani bubble.",
        style = MaterialTheme.typography.bodyLarge, color = LocalExtra.current.muted,
    )
    Spacer(Modifier.height(24.dp))
    Card(Modifier.fillMaxWidth()) {
        Text("Tips", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        listOf(
            "Say \"new paragraph\" or \"bullet\" for structure.",
            "Change your mind out loud: \"at 5, actually 6\".",
            "Add names and jargon to the Dictionary so they're spelled right.",
            "Create snippets: say \"my address\" and get the full address.",
        ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
    }
    Spacer(Modifier.height(24.dp))
    AccentButton("Open Vaani", {
        app.repo.updateSettings { it.copy(onboarded = true) }
        app.platform.onOnboarded()
    }, Modifier.fillMaxWidth())
}
