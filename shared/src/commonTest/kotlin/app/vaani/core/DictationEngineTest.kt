package app.vaani.core

import kotlin.test.Test
import kotlin.test.assertEquals

class DictationEngineTest {
    @Test
    fun retryRestoresTheRecordedVoiceIntent() {
        assertEquals(VoiceIntent.Assistant, voiceIntentForHistoryKind("assistant"))
        assertEquals(VoiceIntent.Translate, voiceIntentForHistoryKind("translate"))
        assertEquals(VoiceIntent.Command, voiceIntentForHistoryKind("command"))
        assertEquals(VoiceIntent.Dictate, voiceIntentForHistoryKind("dictation"))
        assertEquals(VoiceIntent.Dictate, voiceIntentForHistoryKind("unknown"))
    }
}
