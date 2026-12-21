package app.vaani.core

import kotlinx.serialization.Serializable

/** How much the cleanup model is allowed to change what you said. */
@Serializable
enum class CleanupMode(val label: String, val blurb: String) {
    Raw("Raw", "Exact words. Only obvious transcription errors fixed."),
    Clean("Clean", "Removes fillers and false starts, fixes punctuation. Recommended."),
    Polished("Polished", "Rewrites for clarity while keeping your meaning and voice."),
}

@Serializable
enum class Tone(val label: String, val blurb: String) {
    Natural("Natural", "Keeps your own phrasing."),
    Formal("Formal", "Full sentences, capitalised, professional."),
    Casual("Casual", "Relaxed punctuation, contractions."),
    Lowercase("Very casual", "lowercase, minimal punctuation, chat style."),
}

@Serializable
enum class HotkeyMode(val label: String, val blurb: String) {
    Smart("Smart", "Hold to talk, or tap once for hands-free and tap again to stop."),
    Hold("Hold to talk", "Recording runs only while the keys are held."),
    Toggle("Toggle", "Press once to start, press again to stop."),
}

@Serializable
data class DictionaryEntry(
    /** The correct spelling, e.g. "Kubernetes". Also used to bias the speech model. */
    val word: String,
    /** Optional misheard variants that should be replaced with [word]. */
    val misspellings: List<String> = emptyList(),
)

@Serializable
data class Snippet(
    /** Spoken cue, e.g. "my calendar link". */
    val cue: String,
    /** Text inserted when the cue is the whole dictation or appears inside it. */
    val expansion: String,
)

@Serializable
data class HistoryItem(
    val id: String,
    val createdAtMillis: Long,
    val rawText: String,
    val finalText: String,
    val durationMillis: Long,
    val latencyMillis: Long,
    val mode: CleanupMode,
    val language: String? = null,
    val error: String? = null,
    /** Path of retained audio for retry after failure. Null when deleted or never kept. */
    val audioPath: String? = null,
    val kind: String = "dictation",
) {
    val words: Int get() = countWords(finalText)
}

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    val cleanupMode: CleanupMode = CleanupMode.Clean,
    val tone: Tone = Tone.Natural,
    /** ISO-639-1 language code, or null for auto-detect. */
    val language: String? = null,
    val sttModel: String = GroqModels.STT_DEFAULT,
    val llmModel: String = GroqModels.LLM_DEFAULT,
    val hotkey: List<Int> = emptyList(),
    val commandHotkey: List<Int> = emptyList(),
    val hotkeyMode: HotkeyMode = HotkeyMode.Smart,
    val saveHistory: Boolean = true,
    val keepFailedAudio: Boolean = true,
    val playSounds: Boolean = true,
    val restoreClipboard: Boolean = true,
    val pillPosition: PillPosition = PillPosition.BottomCenter,
    val autoListFormatting: Boolean = true,
    val launchAtLogin: Boolean = false,
    val theme: ThemePref = ThemePref.System,
    val customInstructions: String = "",
)

@Serializable
enum class PillPosition(val label: String) { BottomLeft("Bottom left"), BottomCenter("Bottom center"), BottomRight("Bottom right"), TopCenter("Top center") }

@Serializable
enum class ThemePref(val label: String) { System("System"), Light("Light"), Dark("Dark") }

object GroqModels {
    const val STT_DEFAULT = "whisper-large-v3-turbo"
    const val STT_ACCURATE = "whisper-large-v3"
    const val LLM_DEFAULT = "openai/gpt-oss-120b"
    val LLM_FALLBACKS = listOf("openai/gpt-oss-20b", "qwen/qwen3.8-27b")
    val STT_CHOICES = listOf(STT_DEFAULT, STT_ACCURATE)
    val LLM_CHOICES = listOf(LLM_DEFAULT, "openai/gpt-oss-20b", "qwen/qwen3.8-27b")
}

fun countWords(text: String): Int = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

/** Common languages shown first; the speech model accepts many more ISO codes. */
val LANGUAGES: List<Pair<String?, String>> = listOf(
    null to "Auto-detect",
    "en" to "English", "hi" to "Hindi", "kn" to "Kannada", "ta" to "Tamil", "te" to "Telugu",
    "mr" to "Marathi", "bn" to "Bengali", "gu" to "Gujarati", "ml" to "Malayalam", "pa" to "Punjabi",
    "ur" to "Urdu", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian",
    "pt" to "Portuguese", "nl" to "Dutch", "ru" to "Russian", "uk" to "Ukrainian", "pl" to "Polish",
    "tr" to "Turkish", "ar" to "Arabic", "he" to "Hebrew", "fa" to "Persian", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "th" to "Thai", "vi" to "Vietnamese", "id" to "Indonesian",
    "ms" to "Malay", "fil" to "Filipino", "sv" to "Swedish", "no" to "Norwegian", "da" to "Danish",
    "fi" to "Finnish", "el" to "Greek", "cs" to "Czech", "ro" to "Romanian", "hu" to "Hungarian",
)
