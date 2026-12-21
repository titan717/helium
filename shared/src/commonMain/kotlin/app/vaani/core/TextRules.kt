package app.vaani.core

/** Deterministic, local text post-processing. Pure functions so they are easy to test. */
object TextRules {

    /** Phrases Whisper is known to hallucinate on silence or noise. Only dropped when they are the whole output. */
    private val SILENCE_HALLUCINATIONS = setOf(
        "thank you", "thank you.", "thanks for watching", "thanks for watching!", "thank you for watching",
        "thank you for watching.", "you", "bye", "bye.", ".", "subtitles by the amara.org community",
        "please subscribe", "thanks.", "okay.", "so",
    )

    fun isLikelyHallucination(text: String, audioMillis: Long, peakLevel: Float): Boolean {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return true
        if (peakLevel < 0.015f) return true // effectively silent recording
        return audioMillis < 2500 && t in SILENCE_HALLUCINATIONS && peakLevel < 0.06f
    }

    /**
     * Whisper sometimes "echoes" its spelling prompt (the dictionary list) on quiet audio.
     * True when the transcript is essentially just dictionary terms separated by commas.
     */
    fun isDictionaryEcho(text: String, dictionary: List<DictionaryEntry>): Boolean {
        if (dictionary.size < 2) return false
        val terms = dictionary.map { normalizeCue(it.word) }.filter { it.isNotEmpty() }.toSet()
        val parts = text.split(',', ';', '.', '\n').map { normalizeCue(it) }.filter { it.isNotEmpty() }
        if (parts.size < 2) return false
        val hits = parts.count { it in terms }
        return hits >= 2 && hits.toFloat() / parts.size >= 0.8f
    }

    /** Cleans what a language model returned so only insertable text remains. */
    fun sanitizeModelOutput(output: String, input: String): String {
        var s = output
        s = s.replace(Regex("(?s)<think>.*?</think>"), "")
        s = s.replace(Regex("(?s)^```[a-zA-Z]*\\n(.*?)\\n```$"), "$1")
        s = s.replace('\u202f', ' ').replace('\u00a0', ' ')
        s = s.trim()
        s = s.removePrefix("<transcript>").removeSuffix("</transcript>").trim()
        if (s.length >= 2 && s.first() == '"' && s.last() == '"' && !input.trim().startsWith("\"")) {
            s = s.substring(1, s.length - 1).trim()
        }
        // A cleanup pass should not balloon; if it did, the model likely answered instead of cleaning.
        if (input.isNotBlank() && s.length > input.length * 3 + 160) return input.trim()
        return s
    }

    fun applyDictionary(text: String, entries: List<DictionaryEntry>): String {
        var out = text
        for (e in entries) {
            val target = e.word.trim()
            if (target.isEmpty()) continue
            val variants = (e.misspellings + target).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            for (v in variants) {
                out = replaceWholePhrase(out, v, target)
            }
        }
        return out
    }

    fun applySnippets(text: String, snippets: List<Snippet>): String {
        if (snippets.isEmpty()) return text
        val normalized = normalizeCue(text)
        // Whole dictation is a cue: insert the expansion exactly.
        snippets.firstOrNull { normalizeCue(it.cue) == normalized && it.cue.isNotBlank() }?.let { return it.expansion }
        var out = text
        for (s in snippets.sortedByDescending { it.cue.length }) {
            if (s.cue.isBlank()) continue
            out = replaceWholePhrase(out, s.cue.trim(), s.expansion)
        }
        return out
    }

    fun normalizeCue(s: String): String = s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), "").replace(Regex("\\s+"), " ").trim()

    /** Case-insensitive replacement bounded by non-letter/digit characters. Works for any script. */
    fun replaceWholePhrase(text: String, phrase: String, replacement: String): String {
        if (phrase.isEmpty()) return text
        val pattern = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(phrase) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
        // The lambda form inserts the replacement literally (no $-group expansion).
        return pattern.replace(text) { replacement }
    }

    /** Joins inserted text with what is already in the field so words do not collide. */
    fun smartJoin(before: String, insert: String): String {
        if (before.isEmpty() || insert.isEmpty()) return insert
        val last = before.last()
        val first = insert.first()
        val needsSpace = !last.isWhitespace() && !first.isWhitespace() && first !in ".,;:!?)]}" && last !in "([{"
        return if (needsSpace) " $insert" else insert
    }

    /** Very small local fallback when the cleanup model is unavailable. */
    fun basicCleanup(text: String): String {
        var s = text.trim()
        s = s.replace(Regex("(?i)(?<![\\p{L}])(um+|uh+|erm|er|hmm+)(?![\\p{L}])[,.]?\\s*"), "")
        s = s.replace(Regex("\\s{2,}"), " ").trim()
        if (s.isNotEmpty()) s = s.replaceFirstChar { it.uppercaseChar() }
        return s
    }
}
