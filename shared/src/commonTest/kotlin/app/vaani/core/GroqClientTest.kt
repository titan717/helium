package app.vaani.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GroqClientTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test fun transcribeSendsBearerAndParses() = runTest {
        var auth: String? = null
        val engine = MockEngine { req ->
            auth = req.headers[HttpHeaders.Authorization]
            assertTrue(req.url.encodedPath.endsWith("/audio/transcriptions"))
            respond("""{"text":"  hello world "}""", HttpStatusCode.OK, json)
        }
        val c = GroqClient(HttpClient(engine), { "gsk_test" })
        assertEquals("hello world", c.transcribe(Wav.encode(ByteArray(100)), GroqModels.STT_DEFAULT, "en", null))
        assertEquals("Bearer gsk_test", auth)
    }

    @Test fun chatParsesContent() = runTest {
        val engine = MockEngine { respond("""{"choices":[{"message":{"content":"Clean text."}}]}""", HttpStatusCode.OK, json) }
        val c = GroqClient(HttpClient(engine), { "gsk_test" })
        assertEquals("Clean text.", c.chat(GroqModels.LLM_DEFAULT, "sys", "user"))
    }

    @Test fun authErrorIsFriendlyAndFlagged() = runTest {
        val engine = MockEngine { respond("""{"error":{"message":"Invalid API Key","code":"invalid_api_key"}}""", HttpStatusCode.Unauthorized, json) }
        val c = GroqClient(HttpClient(engine), { "gsk_test" })
        val e = assertFailsWith<GroqException> { c.chat("m", "s", "u") }
        assertTrue(e.isAuth)
        assertTrue(e.message!!.contains("API key"))
    }

    @Test fun missingKeyNeverCallsNetwork() = runTest {
        var called = false
        val c = GroqClient(HttpClient(MockEngine { called = true; respond("") }), { null })
        assertFailsWith<GroqException> { c.chat("m", "s", "u") }
        assertEquals(false, called)
    }
}
