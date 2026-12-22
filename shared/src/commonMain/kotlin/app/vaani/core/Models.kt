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
    val context: String? = null,
    val category: AppCategory? = null,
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
    // ---- Helium 2.0 additions. Every field has a default so v1 settings files still load.
    /** Extra languages the user speaks. [language] stays the primary/auto setting. */
    val languages: List<String> = emptyList(),
    /** Target for Translate. Null means "second language in [languages], else English". */
    val translateTarget: String? = null,
    /** Per app-category overrides of [cleanupMode] and [tone]. Missing entries use the global style. */
    val categoryStyles: Map<AppCategory, CategoryStyle> = emptyMap(),
    val historyRetention: HistoryRetention = HistoryRetention.Keep,
    val bubbleSize: Float = 1f,
    val bubbleOpacity: Float = 1f,
    val bubbleShrinkIdle: Boolean = true,
    val bubbleDot: Boolean = false,
    val bubbleShrinkSearch: Boolean = true,
    val bubbleAlwaysVisible: Boolean = false,
    val bubbleHintSeen: Boolean = false,
    val reduceMotion: Boolean = false,
    /** Bumped on migration so we only migrate once. */
    val schema: Int = 1,
) {
    fun styleFor(category: AppCategory): CategoryStyle = categoryStyles[category] ?: CategoryStyle(cleanupMode, tone)

    /** Language Translate writes into. */
    fun translateLanguage(): String = translateTarget
        ?: languages.firstOrNull { it != language }
        ?: if (language == "en") "hi" else "en"
}

@Serializable
data class CategoryStyle(val mode: CleanupMode = CleanupMode.Clean, val tone: Tone = Tone.Natural)

/** Where the user is typing. Picked from the Android package name or the desktop window title. */
@Serializable
enum class AppCategory(val label: String, val blurb: String, val example: String) {
    Personal("Personal messages", "WhatsApp, Telegram, Messages, Instagram", "hey are we still on for tonight? running 10 min late"),
    Work("Work chat", "Slack, Teams, Discord, Google Chat", "Pushed the fix. Can someone review the PR before standup?"),
    Email("Email", "Gmail, Outlook, Spark, Proton Mail", "Hi Priya,\n\nThanks for the update. I'll send the revised deck by Friday.\n\nBest,\nArjun"),
    Other("Everything else", "Notes, docs, browsers and the rest", "Ideas for the launch: a short demo video, a waitlist and a changelog."),
    ;

    companion object {
        private val personal = listOf("whatsapp", "telegram", "org.thoughtcrime", "signal", "messaging", "messages", "mms", "instagram", "facebook.orca", "messenger", "snapchat", "line", "viber", "imessage", "wechat", "kakao")
        private val work = listOf("slack", "teams", "discord", "chat.google", "dynamite", "mattermost", "zoom", "webex", "lark", "rocket.chat", "linear", "jira")
        private val email = listOf("gmail", "outlook", "mail", "spark", "proton", "thunderbird", "superhuman", "hey.com", "yahoo.mobile.client.android.mail", "fastmail")

        /** Classifies a package name ("com.whatsapp") or a window title ("Inbox - Gmail - Chrome"). */
        fun of(hint: String?): AppCategory {
            val h = hint?.lowercase()?.takeIf { it.isNotBlank() } ?: return Other
            return when {
                email.any { it in h } -> Email
                work.any { it in h } -> Work
                personal.any { it in h } -> Personal
                else -> Other
            }
        }
    }
}

@Serializable
enum class HistoryRetention(val label: String, val blurb: String) {
    Keep("Keep", "Stored on this device until you delete it."),
    Day("24 hours", "Older dictations are removed automatically."),
    Never("Never", "Nothing is saved after it's typed."),
}

/** What a recording is for. */
enum class VoiceIntent { Dictate, Command, Assistant, Translate }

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

fun languageName(code: String?): String = LANGUAGES.firstOrNull { it.first == code }?.second ?: code ?: "Auto-detect"
