package app.vaani.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vaani.core.AppCategory
import app.vaani.core.CategoryStyle
import app.vaani.core.CleanupMode
import app.vaani.core.DictationState
import app.vaani.core.DictionaryEntry
import app.vaani.core.HistoryItem
import app.vaani.core.HistoryRetention
import app.vaani.core.Snippet
import app.vaani.core.TextRules
import app.vaani.core.TextSink
import app.vaani.core.Tone
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Home),
    History("History", Icons.Rounded.History),
    Dictionary("Dictionary", Icons.AutoMirrored.Rounded.MenuBook),
    Snippets("Snippets", Icons.AutoMirrored.Rounded.ShortText),
    Style("Style", Icons.Rounded.Tune),
    Settings("Settings", Icons.Rounded.Settings),
}

@Composable
fun HeliumApp(app: AppController, startTab: Tab = Tab.Home) {
    val settings by app.repo.settings.collectAsState()
    HeliumTheme(settings.theme, settings.reduceMotion) {
        AnimatedContent(settings.onboarded, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(250)) }) { onboarded ->
            if (!onboarded) Onboarding(app) else MainShell(app, startTab)
        }
    }
}

@Composable
fun MainShell(app: AppController, startTab: Tab = Tab.Home) {
    var tab by remember { mutableStateOf(startTab) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg) } }
    LaunchedEffect(Unit) { app.repo.pruneHistory() }
    BoxWithConstraints(Modifier.fillMaxSize().heliumBackdrop()) {
        val wide = maxWidth >= 760.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(app, tab) { tab = it }
                Box(Modifier.weight(1f).fillMaxHeight()) { TabContent(app, tab, notify, wide = true) { tab = it } }
            }
        } else {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                TabContent(app, tab, notify, wide = false) { tab = it }
                BottomBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = if (wide) 20.dp else 96.dp)) { d ->
            Snackbar(d, shape = PillShape, containerColor = He.Raised2, contentColor = He.Text)
        }
    }
}

@Composable
private fun Wordmark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HeliumOrb(Modifier.size(34.dp), bars = true)
        Spacer(Modifier.width(10.dp))
        Text("Helium", style = MaterialTheme.typography.titleLarge, color = He.Text)
    }
}

@Composable
private fun Sidebar(app: AppController, tab: Tab, onTab: (Tab) -> Unit) {
    val state by app.engine.state.collectAsState()
    Column(Modifier.width(236.dp).fillMaxHeight().background(He.Bg.copy(alpha = 0.6f)).padding(16.dp)) {
        Box(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) { Wordmark() }
        Spacer(Modifier.height(20.dp))
        Tab.entries.forEach { t -> NavItem(t, t == tab) { onTab(t) }; Spacer(Modifier.height(3.dp)) }
        Spacer(Modifier.weight(1f))
        Card(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(state !is DictationState.Failed, if (state is DictationState.Listening) He.AccentHi else null)
                Spacer(Modifier.width(10.dp))
                Text(when (state) { is DictationState.Listening -> "Listening"; is DictationState.Working -> "Working"; is DictationState.Failed -> "Needs attention"; else -> "Ready" },
                    style = MaterialTheme.typography.labelLarge, color = He.Text)
            }
            app.platform.hotkeyLabel()?.let { hk ->
                Spacer(Modifier.height(12.dp))
                Text("Hold to dictate", style = MaterialTheme.typography.bodySmall, color = He.Muted)
                Spacer(Modifier.height(8.dp))
                KeyCaps(hk)
            }
        }
    }
}

@Composable
private fun NavItem(t: Tab, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressSpring(src, 0.97f).clip(PillShape)
            .background(if (selected) Brush.horizontalGradient(listOf(He.Accent.copy(alpha = 0.22f), He.Accent.copy(alpha = 0.04f))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
            .border(1.dp, if (selected) He.Accent.copy(alpha = 0.35f) else Color.Transparent, PillShape)
            .clickable(src, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(t.icon, null, Modifier.size(19.dp), tint = if (selected) He.AccentSoft else He.Muted)
        Spacer(Modifier.width(12.dp))
        Text(t.label, style = MaterialTheme.typography.labelLarge, color = if (selected) He.Text else He.Muted)
    }
}

/** Floating glass tab bar for phones. */
@Composable
private fun BottomBar(tab: Tab, modifier: Modifier, onTab: (Tab) -> Unit) {
    val tabs = listOf(Tab.Home, Tab.History, Tab.Dictionary, Tab.Style, Tab.Settings)
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(PillShape)
            .background(Brush.verticalGradient(listOf(Color(0xF21A1E27), Color(0xF20C0E12)))).border(1.dp, He.LineStrong, PillShape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        tabs.forEach { t ->
            val sel = tab == t || (t == Tab.Dictionary && tab == Tab.Snippets)
            val src = remember { MutableInteractionSource() }
            val w by animateFloatAsState(if (sel) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 400f))
            Row(
                Modifier.weight(1f + w * 0.9f).pressSpring(src, 0.9f).clip(PillShape)
                    .background(if (sel) Brush.verticalGradient(listOf(He.AccentHi, He.Accent)) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable(src, null) { onTab(t) }.padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, Modifier.size(20.dp), tint = if (sel) Color.White else He.Muted)
                if (sel && w > 0.6f) { Spacer(Modifier.width(6.dp)); Text(t.label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun TabContent(app: AppController, tab: Tab, notify: (String) -> Unit, wide: Boolean, go: (Tab) -> Unit) {
    val pad = if (wide) PaddingValues(start = 40.dp, end = 40.dp, top = 36.dp, bottom = 40.dp) else PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 110.dp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(tab, Modifier.widthIn(max = 900.dp).fillMaxSize(), transitionSpec = {
            (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 40 }) togetherWith fadeOut(tween(120))
        }) { t ->
            when (t) {
                Tab.Home -> HomeScreen(app, pad, wide, go, notify)
                Tab.History -> HistoryScreen(app, pad, notify)
                Tab.Dictionary -> DictionaryScreen(app, pad, wide, go)
                Tab.Snippets -> SnippetsScreen(app, pad, wide, go)
                Tab.Style -> StyleScreen(app, pad)
                Tab.Settings -> SettingsScreen(app, pad, notify)
            }
        }
    }
}

// ---------------------------------------------------------------- Home

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(app: AppController, pad: PaddingValues, wide: Boolean, go: (Tab) -> Unit, notify: (String) -> Unit) {
    val history by app.repo.history.collectAsState()
    val hasKey by app.repo.hasKey.collectAsState()
    val stats = remember(history) { app.repo.stats() }
    var scratch by remember { mutableStateOf("") }
    val state by app.engine.state.collectAsState()
    val sink = remember { TextSink { t -> scratch += TextRules.smartJoin(scratch, t); true } }
    val listening = state is DictationState.Listening
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!wide) { Wordmark(); Spacer(Modifier.weight(1f)) }
            }
        }
        if (!hasKey) item {
            Card(Modifier.fillMaxWidth(), onClick = { go(Tab.Settings) }, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = He.Warn)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add your Groq API key", style = MaterialTheme.typography.titleSmall, color = He.Text)
                        Text("Dictation is paused until a key is saved.", style = MaterialTheme.typography.bodySmall, color = He.Muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = He.Muted)
                }
            }
        }
        item {
            // Hero: the orb is the dictation button.
            Card(Modifier.fillMaxWidth(), padding = 26.dp) {
                val content: @Composable (Modifier) -> Unit = { m ->
                    Column(m) {
                        AccentHeadline(if (listening) "I'm *listening*" else "Say it, *don't* type it", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(app.platform.hotkeyLabel()?.let { "Hold $it in any app, or tap the orb to try it here." } ?: "Tap the bubble in any app, or the orb to try it here.",
                            style = MaterialTheme.typography.bodyMedium, color = He.Muted)
                        Spacer(Modifier.height(16.dp))
                        HeTextField(scratch, { scratch = it }, Modifier.fillMaxWidth(), singleLine = false, minHeight = 96.dp,
                            placeholder = when (val s = state) { is DictationState.Working -> s.stage + "…"; else -> "Your words land here" })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (scratch.isNotEmpty()) {
                                LinkButton("Copy") { app.platform.copyToClipboard(scratch); notify("Copied") }
                                LinkButton("Clear") { scratch = "" }
                            }
                            Spacer(Modifier.weight(1f))
                            (state as? DictationState.Failed)?.let { Text(it.message, style = MaterialTheme.typography.bodySmall, color = He.Warn, maxLines = 2) }
                        }
                    }
                }
                val orb: @Composable () -> Unit = {
                    val src = remember { MutableInteractionSource() }
                    Box(Modifier.size(if (wide) 170.dp else 150.dp).tilt3d(12f).pressSpring(src, 0.92f).clip(CircleShape)
                        .clickable(src, null) { if (listening) app.engine.stop() else app.engine.start(sink, handsFree = true) }, contentAlignment = Alignment.Center) {
                        HeliumOrb(Modifier.fillMaxSize(), level = (state as? DictationState.Listening)?.level ?: 0f, active = listening, working = state is DictationState.Working)
                    }
                }
                if (wide) Row(verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)); Spacer(Modifier.width(24.dp)); orb() }
                else Column(horizontalAlignment = Alignment.CenterHorizontally) { orb(); Spacer(Modifier.height(16.dp)); content(Modifier.fillMaxWidth()) }
            }
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val perRow = if (maxWidth >= 600.dp) 4 else 2
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), maxItemsInEachRow = perRow) {
                    StatCard(Icons.Rounded.TextFields, "Words", stats.words.toString(), Modifier.weight(1f))
                    StatCard(Icons.Rounded.Speed, "Pace", if (stats.wpm > 0) "${stats.wpm} wpm" else "–", Modifier.weight(1f))
                    StatCard(Icons.Rounded.Timer, "Time saved", "${stats.minutesSaved} min", Modifier.weight(1f))
                    StatCard(Icons.Rounded.LocalFireDepartment, "Streak", "${stats.streakDays} day" + if (stats.streakDays == 1) "" else "s", Modifier.weight(1f))
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Recent", if (history.isEmpty()) "Your dictations will show up here." else null, Modifier.weight(1f))
                if (history.size > 4) LinkButton("See all") { go(Tab.History) }
            }
        }
        items(history.take(4), key = { it.id }) { HistoryRow(app, it, notify) }
        item { TipsCard(app.platform.isDesktop) }
    }
}

@Composable
private fun StatCard(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier.tilt3d(6f), padding = 18.dp) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(He.Accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(16.dp), tint = He.AccentSoft)
        }
        Spacer(Modifier.height(12.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = He.Text, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = He.Muted)
    }
}

@Composable
private fun TipsCard(desktop: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = He.AccentHi, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Things to try", style = MaterialTheme.typography.titleMedium, color = He.Text)
        }
        Spacer(Modifier.height(10.dp))
        listOfNotNull(
            "\"Let's meet at 4, actually 5\"" to "only the correction is kept",
            "\"Groceries: milk, eggs, bread\"" to "becomes a tidy list",
            if (desktop) "Select text + Command shortcut" to "say \"make this shorter\"" else "Long-press the bubble" to "Assistant writes replies, Translate switches language",
        ).forEach { (a, b) ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Text(a, style = MaterialTheme.typography.bodyMedium, color = He.Text)
                Text("  →  $b", style = MaterialTheme.typography.bodyMedium, color = He.Muted)
            }
        }
    }
}

// ---------------------------------------------------------------- History

@Composable
private fun HistoryScreen(app: AppController, pad: PaddingValues, notify: (String) -> Unit) {
    val history by app.repo.history.collectAsState()
    val s by app.repo.settings.collectAsState()
    var query by remember { mutableStateOf("") }
    val filtered = remember(history, query) {
        if (query.isBlank()) history else history.filter { it.finalText.contains(query, true) || it.rawText.contains(query, true) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeader("Your *history*", when (s.historyRetention) {
                HistoryRetention.Keep -> "${history.size} dictations, stored only on this device."
                HistoryRetention.Day -> "${history.size} dictations. Anything older than 24 hours is deleted."
                HistoryRetention.Never -> "History is off. Nothing is saved after it's typed."
            }) {
                if (history.isNotEmpty()) GhostButton("Clear", { app.repo.clearHistory(); notify("History cleared") }, icon = Icons.Rounded.DeleteOutline)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryRetention.entries.forEach { r -> Chip(r.label, s.historyRetention == r) { app.repo.setRetention(r) } }
            }
        }
        item { HeTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = "Search your dictations", leading = Icons.Rounded.Search) }
        if (filtered.isEmpty()) item {
            Text(if (history.isEmpty()) "Nothing yet. Your first dictation will appear here." else "No matches.",
                style = MaterialTheme.typography.bodyMedium, color = He.Muted, modifier = Modifier.padding(top = 24.dp))
        }
        items(filtered, key = { it.id }) { HistoryRow(app, it, notify) }
    }
}

@Composable
private fun HistoryRow(app: AppController, item: HistoryItem, notify: (String) -> Unit) {
    var showRaw by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                if (item.error != null) Text("Failed: ${item.error}", style = MaterialTheme.typography.bodyMedium, color = He.Danger)
                else Text(item.finalText, style = MaterialTheme.typography.bodyMedium, color = He.Text, maxLines = if (showRaw) 40 else 4, overflow = TextOverflow.Ellipsis)
                if (showRaw && item.rawText.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("You said: " + item.rawText, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = He.Muted)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(when (item.kind) { "command" -> "Command"; "assistant" -> "Assistant"; "translate" -> "Translate"; else -> item.mode.label })
                    Spacer(Modifier.width(8.dp))
                    Text(listOfNotNull(formatTime(item.createdAtMillis), if (item.error == null) "${item.words} words" else null,
                        if (item.error == null) "${item.latencyMillis} ms" else null).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall, color = He.Faint)
                }
            }
            if (item.error != null && item.audioPath != null) IconPill(Icons.Rounded.Refresh, "Retry", {
                app.engine.retry(item, TextSink { t -> app.platform.copyToClipboard(t); false }); notify("Retrying… the result will be copied")
            })
            if (item.error == null) {
                IconPill(Icons.Rounded.ContentCopy, "Copy", { app.platform.copyToClipboard(item.finalText); notify("Copied") })
                IconPill(if (showRaw) Icons.Rounded.UnfoldLess else Icons.Rounded.CompareArrows, "Compare with what you said", { showRaw = !showRaw })
            }
            IconPill(Icons.Rounded.DeleteOutline, "Delete", { app.repo.deleteHistory(item.id) })
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(text, Modifier.clip(PillShape).background(He.Accent.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall, color = He.AccentSoft)
}

expect fun formatTime(millis: Long): String

// ---------------------------------------------------------------- Dictionary & Snippets

@Composable
private fun SubTabs(current: Tab, go: (Tab) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Dictionary", current == Tab.Dictionary) { go(Tab.Dictionary) }
        Chip("Snippets", current == Tab.Snippets) { go(Tab.Snippets) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryScreen(app: AppController, pad: PaddingValues, wide: Boolean, go: (Tab) -> Unit) {
    val dict by app.repo.dictionary.collectAsState()
    var word by remember { mutableStateOf("") }
    var variants by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeader("Your *dictionary*", "Names, jargon and brands Helium should always spell right.") }
        if (!wide) item { SubTabs(Tab.Dictionary, go) }
        item {
            Card(Modifier.fillMaxWidth()) {
                HeTextField(word, { word = it }, Modifier.fillMaxWidth(), label = "Word or phrase", placeholder = "Kubernetes, Dr. Iyer, Zerodha")
                Spacer(Modifier.height(10.dp))
                HeTextField(variants, { variants = it }, Modifier.fillMaxWidth(), label = "Misheard as (optional, comma separated)", placeholder = "cooper netties, cube nettis")
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Add word", {
                    val w = word.trim()
                    if (w.isNotEmpty()) {
                        val entry = DictionaryEntry(w, variants.split(",").map { it.trim() }.filter { it.isNotEmpty() })
                        app.repo.setDictionary(dict.filterNot { it.word.equals(w, true) } + entry)
                        word = ""; variants = ""
                    }
                }, icon = Icons.Rounded.Add, enabled = word.isNotBlank())
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dict.forEach { e ->
                    Row(Modifier.clip(PillShape).background(He.Raised).border(1.dp, He.Line, PillShape).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(e.word, style = MaterialTheme.typography.labelLarge, color = He.Text)
                            if (e.misspellings.isNotEmpty()) Text("← " + e.misspellings.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = He.Muted)
                        }
                        IconPill(Icons.Rounded.Close, "Remove ${e.word}", { app.repo.setDictionary(dict - e) })
                    }
                }
            }
        }
        item {
            Text("Words are sent to the speech model as spelling hints, and misheard variants are replaced after cleanup.",
                style = MaterialTheme.typography.bodySmall, color = He.Faint)
        }
    }
}

@Composable
private fun SnippetsScreen(app: AppController, pad: PaddingValues, wide: Boolean, go: (Tab) -> Unit) {
    val snippets by app.repo.snippets.collectAsState()
    var cue by remember { mutableStateOf("") }
    var expansion by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeader("Voice *snippets*", "Say a short cue, get the full text: links, addresses, sign-offs.") }
        if (!wide) item { SubTabs(Tab.Snippets, go) }
        item {
            Card(Modifier.fillMaxWidth()) {
                HeTextField(cue, { cue = it }, Modifier.fillMaxWidth(), label = "When I say", placeholder = "my calendar link")
                Spacer(Modifier.height(10.dp))
                HeTextField(expansion, { expansion = it }, Modifier.fillMaxWidth(), label = "Insert", placeholder = "https://cal.com/you/30min", singleLine = false, minHeight = 96.dp)
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Add snippet", {
                    if (cue.isNotBlank() && expansion.isNotBlank()) {
                        app.repo.setSnippets(snippets.filterNot { it.cue.equals(cue.trim(), true) } + Snippet(cue.trim(), expansion))
                        cue = ""; expansion = ""
                    }
                }, icon = Icons.Rounded.Add, enabled = cue.isNotBlank() && expansion.isNotBlank())
            }
        }
        if (snippets.isEmpty()) item { Text("No snippets yet.", style = MaterialTheme.typography.bodyMedium, color = He.Muted) }
        items(snippets, key = { it.cue }) { s ->
            Card(Modifier.fillMaxWidth(), padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("\"${s.cue}\"", style = MaterialTheme.typography.titleSmall, color = He.AccentSoft)
                        Spacer(Modifier.height(4.dp))
                        Text(s.expansion, style = MaterialTheme.typography.bodySmall, color = He.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    IconPill(Icons.Rounded.DeleteOutline, "Delete", { app.repo.setSnippets(snippets - s) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Style (per app category)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleScreen(app: AppController, pad: PaddingValues) {
    val s by app.repo.settings.collectAsState()
    var cat by remember { mutableStateOf(AppCategory.Personal) }
    var custom by remember(s.customInstructions) { mutableStateOf(s.customInstructions) }
    val style = s.styleFor(cat)
    fun set(st: CategoryStyle) = app.repo.updateSettings { it.copy(categoryStyles = it.categoryStyles + (cat to st)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeader("Your *style*", "Helium adapts to where you're typing. Pick a voice for each kind of app.") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCategory.entries.forEach { c -> Chip(c.label, c == cat) { cat = c } }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().tilt3d(3f)) {
                Text(cat.blurb, style = MaterialTheme.typography.bodySmall, color = He.Muted)
                Spacer(Modifier.height(12.dp))
                Text(preview(cat, style), Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(He.Bg.copy(alpha = 0.6f)).border(1.dp, He.Line, RoundedCornerShape(18.dp)).padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge, color = He.Text)
            }
        }
        item { SectionTitle("Tone") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
                Tone.entries.forEach { t -> OptionCard(t.label, t.blurb, style.tone == t, { set(style.copy(tone = t)) }, Modifier.weight(1f)) }
            }
        }
        item { SectionTitle("Editing", "How much Helium changes what you said.") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CleanupMode.entries.forEach { m -> Chip(m.label, style.mode == m) { set(style.copy(mode = m)) } }
            }
            Spacer(Modifier.height(6.dp))
            Text(style.mode.blurb, style = MaterialTheme.typography.bodySmall, color = He.Muted)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                ToggleRow("Smart lists", "Turn spoken enumerations into bullet or numbered lists.", s.autoListFormatting) { v -> app.repo.updateSettings { it.copy(autoListFormatting = v) } }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                SectionTitle("Personal instructions", "Applied everywhere. Example: \"Use British spelling. Write numbers as digits.\"")
                Spacer(Modifier.height(12.dp))
                HeTextField(custom, { custom = it.take(1000) }, Modifier.fillMaxWidth(), singleLine = false, minHeight = 100.dp)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Save", { app.repo.updateSettings { it.copy(customInstructions = custom) } }, enabled = custom != s.customInstructions)
            }
        }
    }
}

/** Static illustration of each tone in each category, so choices are concrete. */
private fun preview(cat: AppCategory, st: CategoryStyle): String {
    val base = cat.example
    return when (st.tone) {
        Tone.Lowercase -> base.lowercase().trimEnd('.', '!')
        Tone.Formal -> when (cat) {
            AppCategory.Personal -> "Hi! Are we still on for tonight? I'm running about ten minutes late."
            AppCategory.Work -> "I've pushed the fix. Could someone review the pull request before stand-up?"
            else -> base
        }
        Tone.Casual -> when (cat) {
            AppCategory.Email -> "Hey Priya,\n\nThanks for the update! I'll send the new deck by Friday.\n\nCheers,\nArjun"
            AppCategory.Work -> "pushed the fix! can someone review the PR before standup?"
            else -> base
        }
        Tone.Natural -> when (cat) {
            AppCategory.Personal -> "Hey, are we still on for tonight? Running 10 min late."
            else -> base
        }
    }
}

