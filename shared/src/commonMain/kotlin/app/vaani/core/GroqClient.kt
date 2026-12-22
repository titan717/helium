package app.vaani.core

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class GroqException(val status: Int, val code: String?, message: String) : Exception(message) {
    val isAuth: Boolean get() = status == 401 || status == 403
    val isRateLimit: Boolean get() = status == 429
    val isModelUnavailable: Boolean get() = status == 404 || code == "model_not_found" || code == "model_decommissioned" || status == 503
}

/**
 * Minimal Groq API client. Talks directly to api.groq.com with the user's own key; Helium has no server.
 * The key is sent only in the Authorization header and never logged.
 */
class GroqClient(
    private val http: HttpClient,
    private val apiKey: () -> String?,
    private val baseUrl: String = "https://api.groq.com/openai/v1",
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun key(): String = apiKey()?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw GroqException(401, "missing_key", "Add your Groq API key in Settings.")

    /** Returns null when the key works, or a human-readable problem. */
    suspend fun validateKey(candidate: String): String? {
        val k = candidate.trim()
        if (!looksLikeGroqKey(k)) return "That doesn't look like a Groq key. It should start with gsk_."
        return try {
            val res = http.get("$baseUrl/models") { header(HttpHeaders.Authorization, "Bearer $k") }
            when {
                res.status.isSuccess() -> null
                res.status.value == 401 -> "Groq rejected this key. Check it was copied fully, or create a new one."
                else -> "Groq returned ${res.status.value}. Try again in a moment."
            }
        } catch (t: Throwable) {
            "Couldn't reach Groq. Check your internet connection."
        }
    }

    suspend fun transcribe(wav: ByteArray, model: String, language: String?, prompt: String?): String {
        val k = key()
        val res = http.submitFormWithBinaryData(
            url = "$baseUrl/audio/transcriptions",
            formData = formData {
                append("model", model)
                append("response_format", "json")
                append("temperature", "0")
                if (!language.isNullOrBlank()) append("language", language)
                if (!prompt.isNullOrBlank()) append("prompt", prompt)
                append("file", wav, Headers.build {
                    append(HttpHeaders.ContentType, "audio/wav")
                    append(HttpHeaders.ContentDisposition, "filename=\"speech.wav\"")
                })
            },
        ) { header(HttpHeaders.Authorization, "Bearer $k") }
        val body = checkOk(res)
        return json.parseToJsonElement(body).jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    }

    suspend fun chat(model: String, system: String, user: String, maxTokens: Int = 2048): String {
        val k = key()
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", maxTokens)
            if (model.startsWith("openai/gpt-oss")) {
                put("reasoning_effort", "low")
                put("include_reasoning", false)
            } else if (model.startsWith("qwen/")) {
                put("reasoning_effort", "none")
            }
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                add(buildJsonObject { put("role", "user"); put("content", user) })
            })
        }
        val res = http.post("$baseUrl/chat/completions") {
            header(HttpHeaders.Authorization, "Bearer $k")
            contentType(ContentType.Application.Json)
            setBody(payload.toString())
        }
        val body = checkOk(res)
        val obj = json.parseToJsonElement(body).jsonObject
        return obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    private suspend fun checkOk(res: HttpResponse): String {
        val body = res.bodyAsText()
        if (res.status.isSuccess()) return body
        val err = runCatching { json.parseToJsonElement(body).jsonObject["error"] as? JsonObject }.getOrNull()
        val msg = err?.get("message")?.jsonPrimitive?.contentOrNull ?: "HTTP ${res.status.value}"
        val code = err?.get("code")?.jsonPrimitive?.contentOrNull
        throw GroqException(res.status.value, code, friendly(res.status.value, msg))
    }

    private fun friendly(status: Int, msg: String): String = when (status) {
        401 -> "Groq rejected your API key. Update it in Settings."
        413 -> "That recording was too long for one request. Try shorter dictations."
        429 -> "Groq rate limit reached. Wait a moment and retry from History."
        in 500..599 -> "Groq is having trouble right now ($status). Your audio was kept for retry."
        else -> msg.take(240)
    }

    companion object {
        fun looksLikeGroqKey(k: String): Boolean = k.startsWith("gsk_") && k.length in 40..120 && k.all { it.isLetterOrDigit() || it == '_' }

        fun defaultHttpConfig(): HttpClient.() -> Unit = {}
    }
}

/** Installs sane timeouts; callers create the engine-specific client. */
fun io.ktor.client.HttpClientConfig<*>.vaaniDefaults() {
    install(HttpTimeout) {
        requestTimeoutMillis = 60_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 60_000
    }
    expectSuccess = false
}
