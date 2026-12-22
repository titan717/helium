package app.vaani.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepositoryTest {
    @Test
    fun importRestoresBoundedHistoryWithoutAudioPaths() {
        val files = MemoryFiles()
        val repo = Repository(files, MemorySecrets) { NOW }
        repo.updateSettings { it.copy(onboarded = true) }
        val oldAudio = files.writeBytes("audio/old.wav", byteArrayOf(1, 2, 3))
        repo.addHistory(HistoryItem("old", NOW, "old", "old", 500, 100, CleanupMode.Clean, error = "failed", audioPath = oldAudio))

        val history = List(Repository.MAX_HISTORY + 1) { index ->
            HistoryItem(
                id = "item-$index",
                createdAtMillis = NOW - index,
                rawText = if (index == 0) "r".repeat(100_001) else "spoken",
                finalText = "result",
                durationMillis = 500,
                latencyMillis = 100,
                mode = CleanupMode.Clean,
                audioPath = "untrusted/path",
                kind = "assistant",
                context = "message context",
                category = AppCategory.Email,
            )
        }
        repo.importAll(encode(ExportBundle(Settings(historyRetention = HistoryRetention.Keep), emptyList(), emptyList(), history)))

        assertEquals(true, repo.settings.value.onboarded)
        assertEquals(Repository.MAX_HISTORY, repo.history.value.size)
        assertEquals("item-0", repo.history.value.first().id)
        assertEquals(100_000, repo.history.value.first().rawText.length)
        assertEquals("message context", repo.history.value.first().context)
        assertEquals(AppCategory.Email, repo.history.value.first().category)
        assertNull(repo.history.value.first().audioPath)
        assertNull(files.readBytes(oldAudio))
        assertTrue(files.readText("history.json")!!.contains("item-0"))
        val exported = Json.decodeFromString(ExportBundle.serializer(), repo.exportAll())
        assertNull(exported.history.first().context)
        assertNull(exported.history.first().audioPath)
    }

    @Test
    fun importAppliesDayAndNeverRetention() {
        val repo = Repository(MemoryFiles(), MemorySecrets) { NOW }
        val bundle = ExportBundle(
            Settings(historyRetention = HistoryRetention.Day),
            emptyList(),
            emptyList(),
            listOf(
                history("old", NOW - DAY - 1),
                history("recent", NOW),
            ),
        )

        repo.importAll(encode(bundle))
        assertEquals(listOf("recent"), repo.history.value.map { it.id })

        repo.importAll(encode(bundle.copy(settings = bundle.settings.copy(historyRetention = HistoryRetention.Never))))
        assertTrue(repo.history.value.isEmpty())
    }

    @Test
    fun importHonorsLegacyHistoryOptOut() {
        val repo = Repository(MemoryFiles(), MemorySecrets) { NOW }
        val legacySettings = Settings(schema = 1, saveHistory = false, historyRetention = HistoryRetention.Keep)
        repo.importAll(encode(ExportBundle(legacySettings, emptyList(), emptyList(), listOf(history("private", NOW)))))

        assertEquals(HistoryRetention.Never, repo.settings.value.historyRetention)
        assertTrue(repo.history.value.isEmpty())
    }

    private fun encode(bundle: ExportBundle) = Json.encodeToString(ExportBundle.serializer(), bundle)

    private fun history(id: String, createdAt: Long) =
        HistoryItem(id, createdAt, "spoken", "result", 500, 100, CleanupMode.Clean)

    private class MemoryFiles : FileStore {
        private val texts = mutableMapOf<String, String>()
        private val binaries = mutableMapOf<String, ByteArray>()

        override fun readText(name: String): String? = texts[name]
        override fun writeText(name: String, content: String) { texts[name] = content }
        override fun writeBytes(name: String, bytes: ByteArray): String {
            val path = "$name-${binaries.size}"
            binaries[path] = bytes
            return path
        }
        override fun readBytes(path: String): ByteArray? = binaries[path]
        override fun delete(path: String) { binaries.remove(path) }
        override val locationDescription = "memory"
    }

    private object MemorySecrets : SecretStore {
        override fun getApiKey(): String? = null
        override fun setApiKey(key: String?) = Unit
        override val backendName = "memory"
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
