package app.vaani.ui

import app.vaani.core.LANGUAGES
import app.vaani.core.Tone
import app.vaani.core.CleanupMode
import app.vaani.core.TextRules
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vaani.core.DictationState
import app.vaani.core.DictionaryEntry
import app.vaani.core.HistoryItem
import app.vaani.core.Snippet
import app.vaani.core.TextSink
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Home),
    History("History", Icons.Rounded.History),
    Dictionary("Dictionary", Icons.Rounded.MenuBook),
    Snippets("Snippets", Icons.AutoMirrored.Rounded.ShortText),
    Style("Style", Icons.Rounded.Tune),
    Settings("Settings", Icons.Rounded.Settings),
}

@Composable
fun VaaniApp(app: AppController) {
    val settings by app.repo.settings.collectAsState()
    VaaniTheme(settings.theme) {
        if (!settings.onboarded) Onboarding(app) else MainShell(app)
    }
}

@Composable
fun MainShell(app: AppController) {
    var tab by remember { mutableStateOf(Tab.Home) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snack.showSnackbar(msg) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 760.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(app, tab) { tab = it }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    TabContent(app, tab, notify, wide = true) { tab = it }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
                }
            }
        } else {
            val mobileTabs = listOf(Tab.Home, Tab.History, Tab.Dictionary, Tab.Style, Tab.Settings)
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snack) },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        mobileTabs.forEach { t ->
                            val sel = tab == t || (t == Tab.Dictionary && tab == Tab.Snippets)
                            NavigationBarItem(sel, { tab = t }, { Icon(t.icon, null) }, label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer))
                        }
                    }
                },
            ) { pad -> Box(Modifier.padding(pad)) { TabContent(app, tab, notify, wide = false) { tab = it } } }
        }
    }
}

@Composable
private fun Sidebar(app: AppController, tab: Tab, onTab: (Tab) -> Unit) {
    val state by app.engine.state.collectAsState()
    Column(
        Modifier.width(232.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.secondary), contentAlignment = Alignment.Center) {
                Waveform(0f, false, MaterialTheme.colorScheme.primary, Modifier.width(18.dp).height(13.dp), bars = 4)
            }
            Spacer(Modifier.width(10.dp))
            Text("Vaani", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(14.dp))
        Tab.entries.forEach { t ->
            val sel = t == tab
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onTab(t) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, null, Modifier.size(19.dp), tint = if (sel) MaterialTheme.colorScheme.primary else LocalExtra.current.muted)
                Spacer(Modifier.width(12.dp))
                Text(t.label, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onSurface else LocalExtra.current.muted)
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.weight(1f))
        Card(Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(state !is DictationState.Failed)
                Spacer(Modifier.width(8.dp))
                Text(
                    when (state) { is DictationState.Listening -> "Listening"; is DictationState.Working -> "Working"; is DictationState.Failed -> "Needs attention"; else -> "Ready" },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            val hk = app.platform.hotkeyLabel()
            if (hk != null) {
                Spacer(Modifier.height(8.dp))
                Text("Hold to dictate", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                Spacer(Modifier.height(6.dp))
                KeyCaps(hk)
            }
        }
    }
}

@Composable
private fun TabContent(app: AppController, tab: Tab, notify: (String) -> Unit, wide: Boolean, go: (Tab) -> Unit) {
    val pad = if (wide) PaddingValues(horizontal = 40.dp, vertical = 32.dp) else PaddingValues(horizontal = 18.dp, vertical = 18.dp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 880.dp).fillMaxSize()) {
            when (tab) {
                Tab.Home -> HomeScreen(app, pad, go, notify)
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
private fun HomeScreen(app: AppController, pad: PaddingValues, go: (Tab) -> Unit, notify: (String) -> Unit) {
    val history by app.repo.history.collectAsState()
    val hasKey by app.repo.hasKey.collectAsState()
    val stats = remember(history) { app.repo.stats() }
    var scratch by remember { mutableStateOf("") }
    val state by app.engine.state.collectAsState()
    val sink = remember { TextSink { t -> scratch += TextRules.smartJoin(scratch, t); true } }
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            PageHeader(greeting(), app.platform.hotkeyLabel()?.let { "Hold $it in any app and start talking." } ?: "Tap the Vaani bubble in any app and start talking.")
        }
        if (!hasKey) item {
            Card(Modifier.fillMaxWidth(), onClick = { go(Tab.Settings) }) {
                Text("Add your Groq API key", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                Text("Dictation is paused until a key is saved. Open Settings.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
            }
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perRow = if (maxWidth >= 600.dp) 4 else 2
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), maxItemsInEachRow = perRow) {
                StatCard("Words dictated", stats.words.toString(), Modifier.weight(1f))
                StatCard("Speaking pace", if (stats.wpm > 0) "${stats.wpm} wpm" else "–", Modifier.weight(1f))
                StatCard("Time saved", "${stats.minutesSaved} min", Modifier.weight(1f))
                StatCard("Streak", "${stats.streakDays} day" + if (stats.streakDays == 1) "" else "s", Modifier.weight(1f))
            }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Scratchpad", "Dictate here to test settings, then copy the result.", Modifier.weight(1f))
                    val listening = state is DictationState.Listening
                    AccentButton(if (listening) "Stop" else "Dictate", { if (listening) app.engine.stop() else app.engine.start(sink, handsFree = true) })
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(scratch, { scratch = it }, Modifier.fillMaxWidth().height(120.dp), shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("Your words land here…") })
                if (scratch.isNotEmpty()) Row {
                    LinkButton("Copy") { app.platform.copyToClipboard(scratch); notify("Copied") }
                    LinkButton("Clear") { scratch = "" }
                }
            }
        }
        item { SectionTitle("Recent", if (history.isEmpty()) "Your dictations will show up here." else null) }
        items(history.take(5), key = { it.id }) { HistoryRow(app, it, notify) }
        if (history.size > 5) item { LinkButton("See all history") { go(Tab.History) } }
        item { Spacer(Modifier.height(8.dp)); TipsCard() }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, padding = 16.dp) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun TipsCard() {
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Things to try", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(8.dp))
        listOf(
            "\"Let's meet at 4, actually 5\" → only the correction is kept.",
            "\"Groceries: milk, eggs, bread and coffee\" → a tidy list.",
            "\"…new paragraph…\" and \"…question mark…\" work as you'd expect.",
            "Select text, hold the Command shortcut and say \"make this shorter\".",
        ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
    }
}

private fun greeting(): String = "Welcome back"

// ---------------------------------------------------------------- History

@Composable
private fun HistoryScreen(app: AppController, pad: PaddingValues, notify: (String) -> Unit) {
    val history by app.repo.history.collectAsState()
    var query by remember { mutableStateOf("") }
    val filtered = remember(history, query) {
        if (query.isBlank()) history else history.filter { it.finalText.contains(query, true) || it.rawText.contains(query, true) }
    }
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeader("History", "${history.size} dictations, stored only on this device.") {
                if (history.isNotEmpty()) GhostButton("Clear all", { app.repo.clearHistory(); notify("History cleared") }, icon = Icons.Rounded.DeleteOutline)
            }
        }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search your dictations") })
        }
        if (filtered.isEmpty()) item {
            Text(if (history.isEmpty()) "Nothing yet. Your first dictation will appear here." else "No matches.",
                style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted, modifier = Modifier.padding(top = 24.dp))
        }
        items(filtered, key = { it.id }) { HistoryRow(app, it, notify) }
    }
}

@Composable
private fun HistoryRow(app: AppController, item: HistoryItem, notify: (String) -> Unit) {
    var showRaw by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                if (item.error != null) {
                    Text("Failed: ${item.error}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                } else {
                    Text(item.finalText, style = MaterialTheme.typography.bodyMedium, maxLines = if (showRaw) 40 else 4, overflow = TextOverflow.Ellipsis)
                }
                if (showRaw && item.rawText.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("You said: " + item.rawText, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = LocalExtra.current.muted)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    listOfNotNull(
                        formatTime(item.createdAtMillis),
                        if (item.kind == "command") "Command" else item.mode.label,
                        if (item.error == null) "${item.words} words" else null,
                        if (item.error == null) "${item.latencyMillis} ms" else null,
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted,
                )
            }
            if (item.error != null && item.audioPath != null) {
                IconButton(onClick = {
                    app.engine.retry(item, TextSink { t -> app.platform.copyToClipboard(t); false })
                    notify("Retrying… the result will be copied")
                }) { Icon(Icons.Rounded.Refresh, "Retry") }
            }
            if (item.error == null) {
                IconButton(onClick = { app.platform.copyToClipboard(item.finalText); notify("Copied") }) { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(18.dp)) }
                IconButton(onClick = { showRaw = !showRaw }) { Icon(Icons.Rounded.Search, "Compare with what you said", Modifier.size(18.dp)) }
            }
            IconButton(onClick = { app.repo.deleteHistory(item.id) }) { Icon(Icons.Rounded.DeleteOutline, "Delete", Modifier.size(18.dp)) }
        }
    }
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
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeader("Dictionary", "Names, jargon and brands Vaani should always spell right.") }
        if (!wide) item { SubTabs(Tab.Dictionary, go) }
        item {
            Card(Modifier.fillMaxWidth()) {
                OutlinedTextField(word, { word = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text("Word or phrase") }, placeholder = { Text("e.g. Kubernetes, Dr. Iyer, Zerodha") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(variants, { variants = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text("Misheard as (optional, comma separated)") }, placeholder = { Text("e.g. cooper netties, cube nettis") })
                Spacer(Modifier.height(12.dp))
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
                    Row(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(MaterialTheme.colorScheme.surface)
                            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(e.word, style = MaterialTheme.typography.labelLarge)
                            if (e.misspellings.isNotEmpty()) Text("← " + e.misspellings.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
                        }
                        IconButton(onClick = { app.repo.setDictionary(dict - e) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Remove ${e.word}", Modifier.size(16.dp)) }
                    }
                }
            }
        }
        item {
            Text("Words are sent to the speech model as spelling hints, and misheard variants are replaced after cleanup.",
                style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        }
    }
}

@Composable
private fun SnippetsScreen(app: AppController, pad: PaddingValues, wide: Boolean, go: (Tab) -> Unit) {
    val snippets by app.repo.snippets.collectAsState()
    var cue by remember { mutableStateOf("") }
    var expansion by remember { mutableStateOf("") }
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeader("Snippets", "Say a short cue, get the full text: links, addresses, sign-offs.") }
        if (!wide) item { SubTabs(Tab.Snippets, go) }
        item {
            Card(Modifier.fillMaxWidth()) {
                OutlinedTextField(cue, { cue = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text("When I say") }, placeholder = { Text("my calendar link") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(expansion, { expansion = it }, Modifier.fillMaxWidth().height(110.dp), shape = RoundedCornerShape(12.dp),
                    label = { Text("Insert") }, placeholder = { Text("https://cal.com/you/30min") })
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Add snippet", {
                    if (cue.isNotBlank() && expansion.isNotBlank()) {
                        app.repo.setSnippets(snippets.filterNot { it.cue.equals(cue.trim(), true) } + Snippet(cue.trim(), expansion))
                        cue = ""; expansion = ""
                    }
                }, icon = Icons.Rounded.Add, enabled = cue.isNotBlank() && expansion.isNotBlank())
            }
        }
        if (snippets.isEmpty()) item { Text("No snippets yet.", style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted) }
        items(snippets, key = { it.cue }) { s ->
            Card(Modifier.fillMaxWidth(), padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("\"${s.cue}\"", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(s.expansion, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { app.repo.setSnippets(snippets - s) }) { Icon(Icons.Rounded.DeleteOutline, "Delete") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Style

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleScreen(app: AppController, pad: PaddingValues) {
    val s by app.repo.settings.collectAsState()
    var custom by remember(s.customInstructions) { mutableStateOf(s.customInstructions) }
    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeader("Style", "Decide how much Vaani edits and how it sounds.") }
        item { SectionTitle("Cleanup") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CleanupMode.entries.forEach { m ->
                    OptionCard(m.label, m.blurb, s.cleanupMode == m, { app.repo.updateSettings { it.copy(cleanupMode = m) } }, Modifier.widthIn(min = 220.dp, max = 270.dp))
                }
            }
        }
        item { SectionTitle("Tone") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tone.entries.forEach { t ->
                    OptionCard(t.label, t.blurb, s.tone == t, { app.repo.updateSettings { it.copy(tone = t) } }, Modifier.widthIn(min = 180.dp, max = 200.dp))
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Smart lists", "Turn spoken enumerations into bullet or numbered lists.", Modifier.weight(1f))
                    androidx.compose.material3.Switch(s.autoListFormatting, { v -> app.repo.updateSettings { it.copy(autoListFormatting = v) } })
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                SectionTitle("Personal instructions", "Formatting preferences applied to every dictation. Example: \"Use British spelling. Write numbers as digits.\"")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(custom, { custom = it.take(1000) }, Modifier.fillMaxWidth().height(110.dp), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Save", { app.repo.updateSettings { it.copy(customInstructions = custom) } }, enabled = custom != s.customInstructions)
            }
        }
        item { SectionTitle("Language") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LANGUAGES.forEach { (code, name) -> Chip(name, s.language == code) { app.repo.updateSettings { it.copy(language = code) } } }
            }
        }
        item { HorizontalDivider(color = LocalExtra.current.line) }
    }
}
