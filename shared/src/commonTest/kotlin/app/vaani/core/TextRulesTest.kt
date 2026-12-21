package app.vaani.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextRulesTest {
    @Test fun silenceIsHallucination() {
        assertTrue(TextRules.isLikelyHallucination("Thank you.", 900, 0.01f))
        assertTrue(TextRules.isLikelyHallucination("", 4000, 0.5f))
        assertFalse(TextRules.isLikelyHallucination("Thank you.", 900, 0.4f))
        assertFalse(TextRules.isLikelyHallucination("Book the flight", 2000, 0.3f))
    }

    @Test fun dictionaryEchoDetected() {
        val dict = listOf(DictionaryEntry("Vaani"), DictionaryEntry("Groq"), DictionaryEntry("Kubernetes"))
        assertTrue(TextRules.isDictionaryEcho("Vaani, Groq, Kubernetes.", dict))
        assertFalse(TextRules.isDictionaryEcho("Deploy Vaani on Kubernetes tonight", dict))
    }

    @Test fun sanitizeStripsThinkingFencesAndQuotes() {
        assertEquals("Hello there.", TextRules.sanitizeModelOutput("<think>hmm</think>\n\"Hello there.\"", "hello there"))
        assertEquals("Hi", TextRules.sanitizeModelOutput("```\nHi\n```", "hi"))
    }

    @Test fun sanitizeRejectsAnswersThatBalloon() {
        val input = "what is the capital of france"
        val essay = "The capital of France is Paris. ".repeat(20)
        assertEquals(input, TextRules.sanitizeModelOutput(essay, input))
    }

    @Test fun dictionaryReplacesWholeWordsOnly() {
        val d = listOf(DictionaryEntry("Groq", listOf("grok", "grock")))
        assertEquals("Use Groq today, Groq!", TextRules.applyDictionary("Use grok today, GROCK!", d))
        assertEquals("grokking stays", TextRules.applyDictionary("grokking stays", d))
    }

    @Test fun replacementIsLiteral() {
        assertEquals("cost \$1", TextRules.replaceWholePhrase("cost one", "one", "\$1"))
    }

    @Test fun snippetsExpand() {
        val s = listOf(Snippet("my email", "me@example.com"))
        assertEquals("me@example.com", TextRules.applySnippets("My email.", s))
        assertEquals("Send it to me@example.com please", TextRules.applySnippets("Send it to my email please", s))
    }

    @Test fun smartJoinAddsSpaceOnlyWhenNeeded() {
        assertEquals(" world", TextRules.smartJoin("hello", "world"))
        assertEquals("world", TextRules.smartJoin("hello ", "world"))
        assertEquals(".", TextRules.smartJoin("hello", "."))
        assertEquals("x", TextRules.smartJoin("", "x"))
        assertEquals("x", TextRules.smartJoin("(", "x"))
    }

    @Test fun basicCleanupDropsFillers() {
        assertEquals("So we ship today", TextRules.basicCleanup("um, so we uh ship today"))
    }

    @Test fun nonLatinScripts() {
        val d = listOf(DictionaryEntry("वाणी", listOf("वानी")))
        assertEquals("मेरा ऐप वाणी है", TextRules.applyDictionary("मेरा ऐप वानी है", d))
    }
}
