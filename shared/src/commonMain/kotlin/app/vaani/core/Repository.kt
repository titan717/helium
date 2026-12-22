package app.vaani.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Local files for app data. Desktop: per-user app-data dir; Android: app-private storage. */
interface FileStore {
    fun readText(name: String): String?
    fun writeText(name: String, content: String)
    fun writeBytes(name: String, bytes: ByteArray): String
    fun readBytes(path: String): ByteArray?
    fun delete(path: String)
    val locationDescription: String
}

/** OS-protected secret storage for the Groq API key (Keychain, Credential Manager, Secret Service, Android Keystore). */
interface SecretStore {
    fun getApiKey(): String?
    fun setApiKey(key: String?)
    val backendName: String
}

data class Stats(val words: Int, val sessions: Int, val wpm: Int, val minutesSaved: Int, val streakDays: Int)

/** Single source of truth for user data. Everything is stored locally. */
class Repository(private val files: FileStore, val secrets: SecretStore, private val now: () -> Long) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private val _settings = MutableStateFlow(load("settings.json", Settings.serializer()) ?: Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(load("history.json", ListSerializer(HistoryItem.serializer())) ?: emptyList())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    private val _dictionary = MutableStateFlow(load("dictionary.json", ListSerializer(DictionaryEntry.serializer())) ?: DEFAULT_DICTIONARY)
    val dictionary: StateFlow<List<DictionaryEntry>> = _dictionary.asStateFlow()

    private val _snippets = MutableStateFlow(load("snippets.json", ListSerializer(Snippet.serializer())) ?: emptyList())
    val snippets: StateFlow<List<Snippet>> = _snippets.asStateFlow()

    private val _hasKey = MutableStateFlow(!secrets.getApiKey().isNullOrBlank())
    val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

    val fileLocation: String get() = files.locationDescription

    fun apiKey(): String? = secrets.getApiKey()

    fun setApiKey(key: String?) {
        secrets.setApiKey(key?.trim()?.takeIf { it.isNotEmpty() })
        _hasKey.value = !secrets.getApiKey().isNullOrBlank()
    }

    fun updateSettings(f: (Settings) -> Settings) {
        _settings.update(f)
        save("settings.json", Settings.serializer(), _settings.value)
    }

    init { migrate(); pruneHistory() }

    /** v1 to v2: carry "save history off" over to the new retention setting. */
    private fun migrate() {
        val s = _settings.value
        if (s.schema < 2) {
            updateSettings { it.copy(schema = 2, historyRetention = if (!it.saveHistory) HistoryRetention.Never else it.historyRetention) }
        }
        if (_dictionary.value.any { it.word == "Vaani" } && _dictionary.value.none { it.word == "Helium" }) {
            setDictionary(_dictionary.value.map { if (it.word == "Vaani") DictionaryEntry("Helium", it.misspellings) else it })
        }
    }

    /** Applies the retention setting. Failed items with retry audio are kept until retried or deleted. */
    fun pruneHistory() {
        val r = _settings.value.historyRetention
        val cutoff = now() - 24L * 60 * 60 * 1000
        val keep = _history.value.filter { item ->
            when (r) {
                HistoryRetention.Keep -> true
                HistoryRetention.Day -> item.createdAtMillis >= cutoff
                HistoryRetention.Never -> item.error != null && item.audioPath != null
            }
        }
        if (keep.size != _history.value.size) {
            (_history.value - keep.toSet()).forEach { it.audioPath?.let(files::delete) }
            _history.value = keep
            persistHistory()
        }
    }

    fun setRetention(r: HistoryRetention) {
        updateSettings { it.copy(historyRetention = r, saveHistory = r != HistoryRetention.Never) }
        pruneHistory()
    }

    fun addHistory(item: HistoryItem) {
        val r = _settings.value.historyRetention
        if ((!_settings.value.saveHistory || r == HistoryRetention.Never) && item.error == null) return
        _history.update { (listOf(item) + it).take(MAX_HISTORY) }
        if (r == HistoryRetention.Day) pruneHistory()
        persistHistory()
    }

    fun replaceHistory(item: HistoryItem) {
        _history.update { list -> list.map { if (it.id == item.id) item else it } }
        persistHistory()
    }

    fun deleteHistory(id: String) {
        _history.value.firstOrNull { it.id == id }?.audioPath?.let { files.delete(it) }
        _history.update { list -> list.filterNot { it.id == id } }
        persistHistory()
    }

    fun clearHistory() {
        _history.value.forEach { it.audioPath?.let(files::delete) }
        _history.value = emptyList()
        persistHistory()
    }

    fun setDictionary(list: List<DictionaryEntry>) {
        _dictionary.value = list
        save("dictionary.json", ListSerializer(DictionaryEntry.serializer()), list)
    }

    fun setSnippets(list: List<Snippet>) {
        _snippets.value = list
        save("snippets.json", ListSerializer(Snippet.serializer()), list)
    }

    fun saveAudio(id: String, wav: ByteArray): String = files.writeBytes("audio/$id.wav", wav)
    fun readAudio(path: String): ByteArray? = files.readBytes(path)
    fun deleteAudio(path: String) = files.delete(path)

    fun stats(): Stats {
        val ok = _history.value.filter { it.error == null }
        val words = ok.sumOf { it.words }
        val mins = ok.sumOf { it.durationMillis } / 60000.0
        val wpm = if (mins > 0.05) (words / mins).toInt() else 0
        // Time saved compared with typing at 40 WPM, the commonly cited average.
        val saved = (words / 40.0 - mins).coerceAtLeast(0.0).toInt()
        val day = 86_400_000L
        val days = ok.map { it.createdAtMillis / day }.toSet()
        var streak = 0
        var d = now() / day
        while (d in days) { streak++; d-- }
        return Stats(words, ok.size, wpm, saved, streak)
    }

    fun exportAll(): String = json.encodeToString(
        ExportBundle.serializer(),
        ExportBundle(_settings.value, _dictionary.value, _snippets.value, _history.value.map { it.copy(audioPath = null, context = null) }),
    )

    fun importAll(text: String) {
        // Imported files are untrusted: bound their size and the number of entries they can add.
        require(text.length <= MAX_IMPORT_CHARS) { "Import file is too large" }
        val b = json.decodeFromString(ExportBundle.serializer(), text)
        setDictionary(b.dictionary.take(MAX_ENTRIES).map { e -> e.copy(word = e.word.take(100), misspellings = e.misspellings.take(20).map { it.take(100) }) })
        setSnippets(b.snippets.take(MAX_ENTRIES))
        val importedSettings = if (b.settings.schema < 2) {
            b.settings.copy(
                schema = 2,
                historyRetention = if (!b.settings.saveHistory) HistoryRetention.Never else b.settings.historyRetention,
            )
        } else b.settings
        updateSettings { importedSettings.copy(onboarded = it.onboarded) }
        _history.value.forEach { it.audioPath?.let(files::delete) }
        _history.value = b.history.take(MAX_HISTORY).map {
            it.copy(
                rawText = it.rawText.take(100_000),
                finalText = it.finalText.take(100_000),
                error = it.error?.take(2_000),
                audioPath = null,
                context = it.context?.take(10_000),
            )
        }
        pruneHistory()
        persistHistory()
    }

    private fun persistHistory() = save("history.json", ListSerializer(HistoryItem.serializer()), _history.value)

    private fun <T> load(name: String, s: KSerializer<T>): T? =
        files.readText(name)?.let { runCatching { json.decodeFromString(s, it) }.getOrNull() }

    private fun <T> save(name: String, s: KSerializer<T>, v: T) = files.writeText(name, json.encodeToString(s, v))

    companion object {
        const val MAX_HISTORY = 2000
        const val MAX_IMPORT_CHARS = 5_000_000
        const val MAX_ENTRIES = 1000
        val DEFAULT_DICTIONARY = listOf(DictionaryEntry("Helium"), DictionaryEntry("Groq", listOf("grok", "grock")))
    }
}

@kotlinx.serialization.Serializable
data class ExportBundle(
    val settings: Settings,
    val dictionary: List<DictionaryEntry>,
    val snippets: List<Snippet>,
    val history: List<HistoryItem>,
)
