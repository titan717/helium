package app.vaani.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface DictationState {
    data object Idle : DictationState
    data class Listening(val level: Float, val startedAt: Long, val command: Boolean, val handsFree: Boolean, val intent: VoiceIntent = VoiceIntent.Dictate) : DictationState
    data class Working(val stage: String, val command: Boolean) : DictationState
    data class Done(val text: String, val inserted: Boolean, val note: String? = null) : DictationState
    data class Failed(val message: String, val canRetry: Boolean, val needsKey: Boolean = false) : DictationState
    data object Empty : DictationState
}

/** Where the finished text goes. Desktop pastes into the focused app; Android uses the accessibility service. */
fun interface TextSink {
    /** Returns true when the text was inserted, false when it was only copied to the clipboard. */
    suspend fun insert(text: String): Boolean
}

enum class Cue { Start, Stop, Error }

/**
 * The dictation pipeline shared by every platform:
 * microphone → Whisper on Groq → cleanup LLM on Groq → snippets + dictionary → insert → local history.
 */
class DictationEngine(
    private val repo: Repository,
    private val groq: GroqClient,
    private val recorderFactory: () -> Recorder,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val playCue: (Cue) -> Unit = {},
) {
    private val _state = MutableStateFlow<DictationState>(DictationState.Idle)
    val state: StateFlow<DictationState> = _state.asStateFlow()

    private var recorder: Recorder? = null
    private var job: Job? = null
    private var commandSelection: String? = null
    private var sink: TextSink? = null
    private var resetJob: Job? = null
    private var intent: VoiceIntent = VoiceIntent.Dictate
    private var appHint: String? = null

    /** Optional: platforms can report where the user is typing (package name or window title). */
    var appResolver: (suspend () -> String?)? = null

    val isListening: Boolean get() = _state.value is DictationState.Listening
    val isBusy: Boolean get() = _state.value is DictationState.Listening || _state.value is DictationState.Working

    /**
     * Starts listening. [selection] non-null enables Command Mode, where speech is an edit instruction.
     * [voiceIntent] Assistant writes a reply or message from a spoken request (using [selection] as context);
     * Translate dictates and translates into the user's translate language.
     */
    fun start(target: TextSink, selection: String? = null, handsFree: Boolean = false, voiceIntent: VoiceIntent? = null, hint: String? = null) {
        if (isBusy) return
        resetJob?.cancel()
        if (!repo.hasKey.value) {
            _state.value = DictationState.Failed("Add your Groq API key to start dictating.", canRetry = false, needsKey = true)
            scheduleReset(4000)
            return
        }
        sink = target
        intent = voiceIntent ?: if (selection != null) VoiceIntent.Command else VoiceIntent.Dictate
        commandSelection = if (intent == VoiceIntent.Command) selection else selection?.takeIf { intent == VoiceIntent.Assistant }
        appHint = hint
        if (hint == null) appResolver?.let { r -> scope.launch { appHint = runCatching { r() }.getOrNull() } }
        val r = recorderFactory()
        try {
            val started = now()
            r.start { lvl ->
                val s = _state.value
                if (s is DictationState.Listening) _state.value = s.copy(level = Levels.display(lvl))
            }
            recorder = r
            _state.value = DictationState.Listening(0f, started, intent == VoiceIntent.Command, handsFree, intent)
            if (repo.settings.value.playSounds) playCue(Cue.Start)
        } catch (e: Throwable) {
            _state.value = DictationState.Failed(e.message ?: "Microphone unavailable.", canRetry = false)
            if (repo.settings.value.playSounds) playCue(Cue.Error)
            scheduleReset(4000)
        }
    }

    /** Command Mode on desktop: the selection is copied after the shortcut is released. */
    fun updateSelection(selection: String) {
        if (commandSelection != null) commandSelection = selection
    }

    fun setHandsFree() {
        val s = _state.value
        if (s is DictationState.Listening) _state.value = s.copy(handsFree = true)
    }

    fun cancel() {
        recorder?.cancel()
        recorder = null
        job?.cancel()
        _state.value = DictationState.Idle
    }

    fun stop() {
        val r = recorder ?: return
        recorder = null
        val rec = r.stop()
        if (repo.settings.value.playSounds) playCue(Cue.Stop)
        val target = sink ?: return
        val selection = commandSelection
        val i = intent
        val hint = appHint
        job = scope.launch { process(rec, target, selection, existing = null, voiceIntent = i, hint = hint) }
    }

    /** Re-runs a failed history item using its retained audio. */
    fun retry(item: HistoryItem, target: TextSink) {
        val path = item.audioPath ?: return
        val wav = repo.readAudio(path) ?: return
        val pcm = Wav.decodePcm(wav)
        job = scope.launch {
            process(
                Recording(pcm, peak = Levels.peak(pcm)),
                target,
                item.context,
                existing = item,
                voiceIntent = voiceIntentForHistoryKind(item.kind),
                categoryOverride = item.category,
            )
        }
    }

    private suspend fun process(
        rec: Recording,
        target: TextSink,
        selection: String?,
        existing: HistoryItem?,
        voiceIntent: VoiceIntent = VoiceIntent.Dictate,
        hint: String? = null,
        categoryOverride: AppCategory? = null,
    ) {
        val base = repo.settings.value
        val category = categoryOverride ?: AppCategory.of(hint)
        val style = base.styleFor(category)
        val settings = base.copy(cleanupMode = style.mode, tone = style.tone)
        val command = voiceIntent == VoiceIntent.Command || (selection != null && voiceIntent == VoiceIntent.Dictate)
        if (rec.durationMillis < 300) {
            _state.value = DictationState.Empty
            scheduleReset(1200)
            return
        }
        val t0 = now()
        val wav = Wav.encode(rec.pcm, rec.sampleRate)
        val id = existing?.id ?: newId()
        var raw = ""
        try {
            _state.value = DictationState.Working("Transcribing", command)
            raw = transcribeWithFallback(wav, settings)
            if (TextRules.isLikelyHallucination(raw, rec.durationMillis, rec.peak) || TextRules.isDictionaryEcho(raw, repo.dictionary.value)) {
                _state.value = DictationState.Empty
                scheduleReset(1500)
                return
            }
            var note: String? = null
            val final: String = if (voiceIntent == VoiceIntent.Assistant) {
                _state.value = DictationState.Working("Writing", false)
                TextRules.sanitizeModelOutput(groqChat(settings, Prompts.assistantSystem(category, settings.tone), Prompts.assistantUser(selection.orEmpty(), raw)), "")
            } else if (voiceIntent == VoiceIntent.Translate) {
                _state.value = DictationState.Working("Translating", false)
                val lang = languageName(settings.translateLanguage())
                TextRules.applyDictionary(TextRules.sanitizeModelOutput(groqChat(settings, Prompts.translateSystem(lang, repo.dictionary.value), Prompts.cleanupUser(raw)), raw), repo.dictionary.value)
            } else if (command) {
                _state.value = DictationState.Working("Editing", true)
                TextRules.sanitizeModelOutput(groqChat(settings, Prompts.COMMAND_SYSTEM, Prompts.commandUser(selection.orEmpty(), raw)), selection.orEmpty() + raw)
            } else {
                val snippetHit = repo.snippets.value.firstOrNull { TextRules.normalizeCue(it.cue) == TextRules.normalizeCue(raw) && it.cue.isNotBlank() }
                if (snippetHit != null) snippetHit.expansion
                else {
                    val cleaned = if (settings.cleanupMode == CleanupMode.Raw && settings.tone == Tone.Natural) raw.trim()
                    else {
                        _state.value = DictationState.Working("Polishing", false)
                        try {
                            val sys = Prompts.cleanupSystem(settings.cleanupMode, settings.tone, settings.autoListFormatting, repo.dictionary.value, settings.customInstructions)
                            TextRules.sanitizeModelOutput(groqChat(settings, sys, Prompts.cleanupUser(raw)), raw)
                        } catch (e: GroqException) {
                            if (e.isAuth) throw e
                            note = "Cleanup unavailable, inserted basic transcript."
                            TextRules.basicCleanup(raw)
                        }
                    }
                    TextRules.applyDictionary(TextRules.applySnippets(cleaned, repo.snippets.value), repo.dictionary.value)
                }
            }
            if (final.isBlank()) {
                _state.value = DictationState.Empty
                scheduleReset(1500)
                return
            }
            val inserted = target.insert(final)
            val latency = now() - t0
            existing?.audioPath?.let { repo.deleteAudio(it) }
            val item = HistoryItem(
                id = id, createdAtMillis = existing?.createdAtMillis ?: now(), rawText = raw, finalText = final,
                durationMillis = rec.durationMillis, latencyMillis = latency, mode = settings.cleanupMode,
                language = settings.language, kind = historyKind(voiceIntent, command), category = category,
            )
            if (existing != null) repo.replaceHistory(item) else repo.addHistory(item)
            _state.value = DictationState.Done(final, inserted, note ?: if (!inserted) "Copied to clipboard. Paste with Ctrl/Cmd+V." else null)
            scheduleReset(if (inserted) 1600 else 3500)
        } catch (e: Throwable) {
            val ge = e as? GroqException
            val keep = settings.keepFailedAudio && ge?.isAuth != true
            val path = if (keep) runCatching { repo.saveAudio(id, wav) }.getOrNull() else null
            val msg = ge?.message ?: "Network problem: couldn't reach Groq."
            val retryPath = path ?: existing?.audioPath
            val item = HistoryItem(
                id = id, createdAtMillis = existing?.createdAtMillis ?: now(), rawText = raw, finalText = "",
                durationMillis = rec.durationMillis, latencyMillis = now() - t0, mode = settings.cleanupMode,
                error = msg, audioPath = retryPath, kind = historyKind(voiceIntent, command),
                context = selection.takeIf { retryPath != null }, category = category,
            )
            if (existing != null) repo.replaceHistory(item) else repo.addHistory(item)
            _state.value = DictationState.Failed(msg, canRetry = retryPath != null, needsKey = ge?.isAuth == true)
            if (settings.playSounds) playCue(Cue.Error)
            scheduleReset(5000)
        }
    }

    private suspend fun transcribeWithFallback(wav: ByteArray, s: Settings): String {
        val prompt = Prompts.sttPrompt(repo.dictionary.value)
        return try {
            groq.transcribe(wav, s.sttModel, s.language, prompt)
        } catch (e: GroqException) {
            if (!e.isModelUnavailable) throw e
            val alt = GroqModels.STT_CHOICES.first { it != s.sttModel }
            groq.transcribe(wav, alt, s.language, prompt)
        }
    }

    private suspend fun groqChat(s: Settings, system: String, user: String): String {
        val chain = (listOf(s.llmModel) + GroqModels.LLM_FALLBACKS + GroqModels.LLM_DEFAULT).distinct()
        var last: GroqException? = null
        for (m in chain) {
            try {
                return groq.chat(m, system, user)
            } catch (e: GroqException) {
                if (e.isAuth) throw e
                last = e
                if (!(e.isModelUnavailable || e.isRateLimit || e.status >= 500)) throw e
            }
        }
        throw last ?: GroqException(500, null, "Cleanup model unavailable.")
    }

    private fun scheduleReset(ms: Long) {
        resetJob?.cancel()
        resetJob = scope.launch {
            delay(ms)
            if (_state.value !is DictationState.Listening && _state.value !is DictationState.Working) _state.value = DictationState.Idle
        }
    }

    private fun historyKind(intent: VoiceIntent, command: Boolean): String = when {
        intent == VoiceIntent.Assistant -> "assistant"
        intent == VoiceIntent.Translate -> "translate"
        command -> "command"
        else -> "dictation"
    }

    private fun newId(): String = now().toString(36) + Random.nextLong().toULong().toString(36).take(6)
}

internal fun voiceIntentForHistoryKind(kind: String): VoiceIntent = when (kind) {
    "assistant" -> VoiceIntent.Assistant
    "translate" -> VoiceIntent.Translate
    "command" -> VoiceIntent.Command
    else -> VoiceIntent.Dictate
}
