package app.vaani.ui

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.BoxWithConstraints

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.vaani.core.DictationState
import app.vaani.core.HotkeyMode
import app.vaani.core.LANGUAGES
import app.vaani.core.TextRules
import app.vaani.core.TextSink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** One screen of onboarding. Permission steps carry their [PermissionStep]. */
private sealed class Step(val key: String) {
    data object Welcome : Step("welcome")
    data object Value : Step("value")
    data object How : Step("how")
    data object Key : Step("key")
    data object Practice : Step("practice")
    data object Languages : Step("languages")
    data object Orbit : Step("orbit")
    data object Shortcut : Step("shortcut")
    class Perm(val p: PermissionStep) : Step("perm-" + p.id)
    data object Ready : Step("ready")
}

private val MIC_IDS = setOf("mic", "microphone")

@Composable
fun Onboarding(app: AppController, startStep: Int = 0) {
    val steps = remember {
        buildList {
            add(Step.Welcome); add(Step.Value); add(Step.How); add(Step.Key); add(Step.Practice); add(Step.Languages); add(Step.Orbit)
            if (app.platform.isDesktop) add(Step.Shortcut)
            app.platform.permissions.filter { it.id !in MIC_IDS }.forEach { add(Step.Perm(it)) }
            add(Step.Ready)
        }
    }
    var index by remember { mutableIntStateOf(startStep) }
    var forward by remember { mutableStateOf(true) }
    val step = steps[index]
    val next = { if (index < steps.lastIndex) { forward = true; index++ } }
    val back = { if (index > 0) { forward = false; index-- } }

    Box(Modifier.fillMaxSize().heliumBackdrop()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 22.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                if (index > 0 && step != Step.Ready) IconPill(Icons.AutoMirrored.Rounded.ArrowBack, "Back", back, tint = He.Text)
                else Spacer(Modifier.size(36.dp))
                Spacer(Modifier.width(10.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    steps.forEachIndexed { i, _ ->
                        val on by animateFloatAsState(if (i <= index) 1f else 0f, tween(350))
                        Box(Modifier.weight(1f).height(3.dp).clip(PillShape).background(He.Raised2)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(on).clip(PillShape).background(Brush.horizontalGradient(listOf(He.AccentHi, He.Accent))))
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Spacer(Modifier.size(36.dp))
            }
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { dir * it / 5 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(260)) { -dir * it / 6 } + fadeOut(tween(200)))
                },
                modifier = Modifier.weight(1f),
            ) { i ->
                // Center short steps vertically; long ones scroll.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                val minH = maxHeight
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = minH).padding(top = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.Center) {
                        when (val s = steps[i]) {
                            Step.Welcome -> Welcome(next)
                            Step.Value -> ValueStep(next)
                            Step.How -> HowStep(app, next)
                            Step.Key -> KeyStep(app, next)
                            Step.Practice -> PracticeStep(app, next)
                            Step.Languages -> LanguagesStep(app, next)
                            Step.Orbit -> OrbitStep(next)
                            Step.Shortcut -> ShortcutStep(app, next)
                            is Step.Perm -> PermStep(s.p, next)
                            Step.Ready -> ReadyStep(app)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun StepTitle(eyebrow: String?, title: String, body: String?) {
    if (eyebrow != null) { Eyebrow(eyebrow); Spacer(Modifier.height(16.dp)) }
    AccentHeadline(title, style = MaterialTheme.typography.headlineLarge)
    if (body != null) {
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = He.Muted)
    }
    Spacer(Modifier.height(24.dp))
}

// ------------------------------------------------------------ 1. Welcome

@Composable
private fun Welcome(next: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        HeliumOrb(Modifier.size(230.dp).tilt3d(10f))
        Spacer(Modifier.height(18.dp))
        Text("Helium", style = MaterialTheme.typography.titleLarge, color = He.Muted)
        Spacer(Modifier.height(10.dp))
        AccentHeadline("Lighter than *typing*.", style = MaterialTheme.typography.displaySmall, align = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("Talk in any app. Helium writes it clean, fast and in your voice.", style = MaterialTheme.typography.bodyLarge, color = He.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(34.dp))
        PrimaryButton("Get started", next, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.ArrowForward)
        Spacer(Modifier.height(14.dp))
        Text("Free  ·  Your own Groq key  ·  No account", style = MaterialTheme.typography.bodySmall, color = He.Faint, textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------ 2. Value

@Composable
private fun ValueStep(next: () -> Unit) {
    StepTitle("Why voice", "Speak *4x faster* than you type", "Most people type about 40 words a minute. They speak around 150.")
    Card(Modifier.fillMaxWidth().tilt3d(4f)) {
        val p by animateFloatAsState(1f, tween(1400, easing = FastOutSlowInEasing))
        var start by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(150); start = true }
        val grow by animateFloatAsState(if (start) 1f else 0f, tween(1300, easing = FastOutSlowInEasing))
        SpeedBar("Typing", "40 wpm", 0.27f * grow * p, He.Faint)
        Spacer(Modifier.height(16.dp))
        SpeedBar("Speaking with Helium", "150 wpm", 1f * grow, He.Accent)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("No ums", "Fillers vanish", Modifier.weight(1f))
            MiniStat("Self-fixing", "\"5, actually 6\"", Modifier.weight(1f))
            MiniStat("Any app", "Bubble or hotkey", Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(28.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

@Composable
private fun SpeedBar(label: String, value: String, frac: Float, color: Color) {
    Row { Text(label, style = MaterialTheme.typography.titleSmall, color = He.Text, modifier = Modifier.weight(1f)); Text(value, style = MaterialTheme.typography.labelLarge, color = if (color == He.Accent) He.AccentSoft else He.Muted) }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().height(14.dp).clip(PillShape).background(He.Bg)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0.001f, 1f)).then(if (color == He.Accent) Modifier.glow(He.Accent, 10.dp, 0.6f) else Modifier)
            .clip(PillShape).background(if (color == He.Accent) Brush.horizontalGradient(listOf(He.AccentDeep, He.Accent, He.AccentHi)) else Brush.horizontalGradient(listOf(color, color))))
    }
}

@Composable
private fun MiniStat(title: String, body: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(He.Bg.copy(alpha = 0.55f)).border(1.dp, He.Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = He.Text)
        Spacer(Modifier.height(2.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = He.Muted)
    }
}

// ------------------------------------------------------------ 3. How it works

@Composable
private fun HowStep(app: AppController, next: () -> Unit) {
    StepTitle("Three steps", "How it *works*", null)
    val trigger = if (app.platform.isDesktop) "Hold your shortcut in any app" else "Tap the bubble in any text field"
    val items = listOf(
        Triple(Icons.Rounded.TouchApp, trigger, if (app.platform.isDesktop) "Or tap it once for hands-free and tap again to stop." else "It floats over the app you're typing in and hides when you're not."),
        Triple(Icons.Rounded.GraphicEq, "Talk like you normally would", "Ramble, pause, change your mind. Hinglish and other mixes are fine."),
        Triple(Icons.Rounded.AutoAwesome, "Helium types the clean version", "Punctuated, formatted and matched to the app: casual in chats, polished in email."),
    )
    items.forEachIndexed { i, (icon, t, b) ->
        Card(Modifier.fillMaxWidth().padding(vertical = 6.dp).tilt3d(4f), padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).glow(He.Accent, 10.dp, 0.4f, 16.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(He.AccentHi, He.AccentDeep))), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("${i + 1}.  $t", style = MaterialTheme.typography.titleMedium, color = He.Text)
                    Spacer(Modifier.height(3.dp))
                    Text(b, style = MaterialTheme.typography.bodySmall, color = He.Muted)
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

// ------------------------------------------------------------ 4. Groq key

@Composable
private fun KeyStep(app: AppController, next: () -> Unit) {
    val hasKey by app.repo.hasKey.collectAsState()
    var key by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    StepTitle("Connect Groq", "Add your free *Groq* key", "Helium runs on Groq's Whisper and a fast language model, billed to your own account. The free tier covers daily dictation.")
    Card(Modifier.fillMaxWidth()) {
        listOf(
            "Open console.groq.com/keys and sign in.",
            "Create an API key, name it \"Helium\" and copy it.",
            "Paste it below. It starts with gsk_.",
        ).forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(He.Accent.copy(alpha = 0.16f)).border(1.dp, He.Accent.copy(alpha = 0.4f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = He.AccentSoft)
                }
                Spacer(Modifier.width(12.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium, color = He.Text)
            }
        }
        Spacer(Modifier.height(12.dp))
        GhostButton("Open Groq console", { app.platform.openUrl("https://console.groq.com/keys") }, icon = Icons.Rounded.OpenInNew)
    }
    Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        HeTextField(key, { key = it.trim(); error = null }, Modifier.weight(1f),
            label = if (hasKey) "Key saved. Paste a new one to replace it" else "Groq API key", placeholder = "gsk_…", leading = Icons.Rounded.Key,
            visual = if (show) VisualTransformation.None else PasswordVisualTransformation(), supporting = error,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        Spacer(Modifier.width(6.dp))
        IconPill(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide key" else "Show key", { show = !show })
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = He.Faint)
        Spacer(Modifier.width(6.dp))
        Text("Stored in ${app.repo.secrets.backendName}. Only ever sent to api.groq.com.", style = MaterialTheme.typography.bodySmall, color = He.Faint)
    }
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PrimaryButton(if (checking) "Checking…" else if (key.isEmpty() && hasKey) "Continue" else "Verify and continue", {
            if (key.isEmpty() && hasKey) { next(); return@PrimaryButton }
            checking = true
            scope.launch {
                val problem = app.groq.validateKey(key)
                checking = false
                if (problem == null) { app.repo.setApiKey(key); next() } else error = problem
            }
        }, Modifier.weight(1f), enabled = !checking && (key.isNotEmpty() || hasKey))
        if (checking) { Spacer(Modifier.width(12.dp)); CircularProgressIndicator(Modifier.size(20.dp), color = He.AccentHi, strokeWidth = 2.dp) }
    }
}

// ------------------------------------------------------------ 5. Practice (mock chat)

@Composable
private fun PracticeStep(app: AppController, next: () -> Unit) {
    var draft by remember { mutableStateOf("") }
    val sent = remember { mutableStateListOf<String>() }
    val state by app.engine.state.collectAsState()
    val sink = remember { TextSink { t -> draft = draft + TextRules.smartJoin(draft, t); true } }
    val listening = state is DictationState.Listening
    val mic = app.platform.permissions.firstOrNull { it.id in MIC_IDS }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val micOk = remember(tick) { mic?.isGranted() ?: true }

    StepTitle("Try it", "Reply to *Maya*", "Tap the orb and say: \"yeah um 8 works, actually make it 8:30\".")
    Column(Modifier.fillMaxWidth().clip(CardShape).background(Color(0xFF0B141A)).border(1.dp, He.Line, CardShape)) {
        // chat header
        Row(Modifier.fillMaxWidth().background(Color(0xFF1F2C34)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFFFB36B), Color(0xFFE5577A)))), contentAlignment = Alignment.Center) {
                Text("M", style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Maya", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(if (listening) "you're talking…" else "online", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8696A0))
            }
            Icon(Icons.Rounded.Videocam, null, tint = Color(0xFFAEBAC1), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(16.dp))
            Icon(Icons.Rounded.Call, null, tint = Color(0xFFAEBAC1), modifier = Modifier.size(18.dp))
        }
        Column(Modifier.fillMaxWidth().heightIn(min = 190.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ChatBubble("hey! dinner tonight still on? what time works for you", mine = false)
            sent.forEach { ChatBubble(it, mine = true) }
        }
        // input bar
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(PillShape).background(Color(0xFF1F2C34)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(draft.ifEmpty { when (val s = state) { is DictationState.Working -> s.stage + "…"; is DictationState.Listening -> "Listening…"; else -> "Message" } },
                    style = MaterialTheme.typography.bodyMedium, color = if (draft.isEmpty()) Color(0xFF8696A0) else Color.White)
            }
            Spacer(Modifier.width(8.dp))
            if (draft.isNotBlank() && !listening) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF00A884)).clickable { sent.add(draft.trim()); draft = "" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            } else {
                val src = remember { MutableInteractionSource() }
                Box(Modifier.size(52.dp).pressSpring(src, 0.9f).clickable(src, null) {
                    if (!micOk) mic?.request?.invoke()
                    else if (listening) app.engine.stop() else app.engine.start(sink, handsFree = true, hint = "com.whatsapp")
                }, contentAlignment = Alignment.Center) {
                    val l = (state as? DictationState.Listening)?.level ?: 0f
                    HeliumOrb(Modifier.fillMaxSize(), level = l, active = listening, working = state is DictationState.Working)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    val status = when (val s = state) {
        is DictationState.Failed -> s.message
        DictationState.Empty -> "Didn't catch that. Try again a little louder."
        is DictationState.Done -> "That's what Helium typed. Hit send, or tap the orb again."
        else -> if (!micOk) "Tap the orb to allow the microphone." else "Helium uses a casual style in chats like this one."
    }
    Text(status, style = MaterialTheme.typography.bodySmall, color = if (state is DictationState.Failed) He.Warn else He.Muted)
    Spacer(Modifier.height(24.dp))
    PrimaryButton(if (sent.isEmpty() && draft.isBlank()) "Skip for now" else "Nice, continue", { if (listening) app.engine.cancel(); next() }, Modifier.fillMaxWidth())
}

@Composable
private fun ChatBubble(text: String, mine: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(text, Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp, 16.dp, if (mine) 4.dp else 16.dp, if (mine) 16.dp else 4.dp))
            .background(if (mine) Color(0xFF005C4B) else Color(0xFF1F2C34)).padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE9EDEF))
    }
}

// ------------------------------------------------------------ 6. Languages

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagesStep(app: AppController, next: () -> Unit) {
    val s by app.repo.settings.collectAsState()
    val picked = remember { mutableStateListOf<String>().apply { addAll(s.languages.ifEmpty { listOfNotNull(s.language ?: "en") }) } }
    StepTitle("Languages", "What do you *speak*?", "Pick every language you use. With more than one, Helium detects which one you're speaking, and Translate writes into your second language.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LANGUAGES.filter { it.first != null }.take(24).forEach { (code, name) ->
            val i = picked.indexOf(code)
            Chip(if (i >= 0) "${i + 1}  $name" else name, i >= 0) { if (i >= 0) picked.remove(code!!) else picked.add(code!!) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text("More are in Settings. Mixed speech like Hinglish works with auto-detect.", style = MaterialTheme.typography.bodySmall, color = He.Faint)
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Continue", {
        val list = picked.toList()
        app.repo.updateSettings { it.copy(languages = list, language = if (list.size == 1) list.first() else null) }
        next()
    }, Modifier.fillMaxWidth(), enabled = picked.isNotEmpty())
}

// ------------------------------------------------------------ 7. App orbit

@Composable
private fun OrbitStep(next: () -> Unit) {
    StepTitle("Everywhere", "Works in every *app*", "If it has a text box, Helium can type into it. Style adapts to where you are.")
    val apps = listOf("WhatsApp", "Gmail", "Slack", "Notion", "ChatGPT", "Docs", "Telegram", "Outlook", "Discord", "Chrome", "Messages", "LinkedIn")
    val reduce = LocalExtra.current.reduceMotion
    val inf = rememberInfiniteTransition()
    val angle by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(48_000, easing = LinearEasing)))
    Box(Modifier.fillMaxWidth().height(330.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(310.dp).drawBehind {
            drawCircle(He.Line, size.minDimension * 0.47f, style = Stroke(1.dp.toPx()))
            drawCircle(He.Line, size.minDimension * 0.30f, style = Stroke(1.dp.toPx()))
        })
        HeliumOrb(Modifier.size(120.dp))
        Layout(content = {
            apps.forEach { a ->
                Text(a, Modifier.clip(PillShape).background(He.Raised).border(1.dp, He.LineStrong, PillShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = He.Text)
            }
        }, modifier = Modifier.size(330.dp)) { measurables, constraints ->
            val ps = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                val cx = constraints.maxWidth / 2f; val cy = constraints.maxHeight / 2f
                ps.forEachIndexed { i, p ->
                    val ring = if (i % 2 == 0) 0.45f else 0.29f
                    val dir = if (i % 2 == 0) 1f else -1.4f
                    val a = (((if (reduce) 0f else angle) * dir + i * (360.0 / ps.size)) * kotlin.math.PI / 180.0)
                    val r = constraints.maxWidth * ring
                    p.place((cx + r * cos(a) - p.width / 2).toInt(), (cy + r * sin(a) * 0.92 - p.height / 2).toInt())
                }
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

// ------------------------------------------------------------ Desktop shortcut

@Composable
private fun ShortcutStep(app: AppController, next: () -> Unit) {
    val settings by app.repo.settings.collectAsState()
    StepTitle("Your shortcut", "One shortcut, *every* app", "Hold it and talk, let go to insert. Or tap once for hands-free and tap again to stop.")
    Card(Modifier.fillMaxWidth()) {
        Text("Dictation", style = MaterialTheme.typography.titleMedium, color = He.Text)
        Spacer(Modifier.height(10.dp))
        app.platform.HotkeyEditor(command = false)
        Spacer(Modifier.height(18.dp))
        Text("Command Mode", style = MaterialTheme.typography.titleMedium, color = He.Text)
        Text("Select text, press this and say what to change: \"make this friendlier\".", style = MaterialTheme.typography.bodySmall, color = He.Muted)
        Spacer(Modifier.height(10.dp))
        app.platform.HotkeyEditor(command = true)
    }
    Spacer(Modifier.height(14.dp))
    HotkeyMode.entries.forEach { m ->
        OptionCard(m.label, m.blurb, settings.hotkeyMode == m, { app.repo.updateSettings { it.copy(hotkeyMode = m) } }, Modifier.fillMaxWidth().padding(vertical = 5.dp))
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Continue", next, Modifier.fillMaxWidth())
}

// ------------------------------------------------------------ Permission steps

@Composable
private fun PermStep(p: PermissionStep, next: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(800); tick++ } }
    val granted = remember(tick) { p.isGranted() }
    var sheet by remember { mutableStateOf(false) }
    val needsDisclosure = p.id == "a11y"
    val icon: ImageVector = when (p.id) {
        "overlay" -> Icons.Rounded.BubbleChart; "a11y", "accessibility" -> Icons.Rounded.Keyboard; "battery" -> Icons.Rounded.BatteryChargingFull
        "notif" -> Icons.Rounded.NotificationsActive; else -> Icons.Rounded.Shield
    }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(96.dp).tilt3d(10f).glow(if (granted) He.Success else He.Accent, 26.dp, 0.55f, 32.dp).clip(RoundedCornerShape(32.dp))
                    .background(Brush.linearGradient(if (granted) listOf(Color(0xFF6BF0B8), Color(0xFF1FA673)) else listOf(He.AccentHi, He.AccentDeep))),
                    contentAlignment = Alignment.Center) {
                    Icon(if (granted) Icons.Rounded.Check else icon, null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
            }
            StepTitle(if (p.optional) "Optional" else "Permission", permTitle(p), p.why)
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically) { StatusDot(true); Spacer(Modifier.width(10.dp)); Text("Allowed", style = MaterialTheme.typography.titleSmall, color = He.Success) }
                Spacer(Modifier.height(22.dp))
                PrimaryButton("Continue", next, Modifier.fillMaxWidth())
            } else {
                PrimaryButton(p.actionLabel, { if (needsDisclosure) sheet = true else { p.request(); tick++ } }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LinkButton(if (p.optional) "Skip" else "Do this later", next) }
            }
        }
    }
    if (sheet) DisclosureSheet(onAgree = { sheet = false; p.request() }, onDismiss = { sheet = false })
}

private fun permTitle(p: PermissionStep): String = when (p.id) {
    "overlay" -> "Let the bubble *float*"
    "a11y" -> "Let Helium *type* for you"
    "accessibility" -> "Let Helium *paste* for you"
    "battery" -> "Keep Helium *awake*"
    "notif" -> "Stay *in the loop*"
    else -> p.title.substringBefore(" (").let { "$it *access*" }
}

/** Prominent disclosure required before sending users to the Accessibility settings. */
@Composable
private fun DisclosureSheet(onAgree: () -> Unit, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Dialog(onDismiss) {
        AnimatedVisibility(shown, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(He.Surface).border(1.dp, He.LineStrong, RoundedCornerShape(28.dp)).padding(24.dp)) {
                Box(Modifier.width(40.dp).height(4.dp).clip(PillShape).background(He.LineStrong).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(18.dp))
                AccentHeadline("Before you *turn it on*", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(14.dp))
                listOf(
                    Icons.Rounded.Keyboard to "Helium uses the Accessibility API to type your dictated text into the field you're focused on.",
                    Icons.Rounded.Visibility to "It checks which kind of field is focused, so the bubble shows up only while you type and hides on password fields.",
                    Icons.Rounded.Apps to "It reads the app's package name (like com.whatsapp) to pick a style. It does not read your screen, messages or keystrokes.",
                    Icons.Rounded.CloudOff to "Nothing from Accessibility is stored or sent anywhere. Only your recorded voice goes to Groq for transcription.",
                ).forEach { (ic, t) ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Icon(ic, null, tint = He.AccentSoft, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(t, style = MaterialTheme.typography.bodyMedium, color = He.Text)
                    }
                }
                Spacer(Modifier.height(18.dp))
                PrimaryButton("Agree and open settings", onAgree, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LinkButton("Not now", onDismiss) }
            }
        }
    }
}

@Composable
private fun Dialog(onDismiss: () -> Unit, content: @Composable () -> Unit) =
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) { content() }

// ------------------------------------------------------------ Ready

@Composable
private fun ReadyStep(app: AppController) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(10.dp))
        HeliumOrb(Modifier.size(180.dp).tilt3d(10f), active = false)
        Spacer(Modifier.height(20.dp))
        AccentHeadline("You're *ready*.", style = MaterialTheme.typography.displaySmall, align = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        val hk = app.platform.hotkeyLabel()
        Text(if (hk != null) "Click into any text box, hold $hk and talk. Helium waits in your menu bar or tray."
            else "Open any app, tap a text box and tap the bubble. Long-press it for Assistant and Translate.",
            style = MaterialTheme.typography.bodyLarge, color = He.Muted, textAlign = TextAlign.Center)
        if (hk != null) { Spacer(Modifier.height(14.dp)); KeyCaps(hk) }
    }
    Spacer(Modifier.height(24.dp))
    Card(Modifier.fillMaxWidth()) {
        Text("Try these", style = MaterialTheme.typography.titleMedium, color = He.Text)
        Spacer(Modifier.height(8.dp))
        listOf(
            "\"new paragraph\" and \"bullet\" add structure",
            "\"at 5, actually 6\" keeps only the fix",
            "Add names to the Dictionary so they're spelled right",
            "Snippets: say \"my address\", get the full address",
        ).forEach {
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(He.AccentHi)); Spacer(Modifier.width(10.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = He.Text)
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Start using Helium", {
        app.repo.updateSettings { it.copy(onboarded = true) }
        app.platform.onOnboarded()
    }, Modifier.fillMaxWidth())
}
