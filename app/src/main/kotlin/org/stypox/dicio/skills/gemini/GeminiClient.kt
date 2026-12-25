package org.stypox.dicio.skills.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

/**
 * Minimal client for the Google Gemini `generateContent` REST API (free tier available with an
 * API key from https://aistudio.google.com/apikey).
 */
object GeminiClient {
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

    private const val SYSTEM_PROMPT =
        "You are a voice assistant. Your answer will be read aloud, so reply in at most three " +
        "short sentences of plain text, with no markdown, lists, emojis or URLs. " +
        "Reply in the same language as the question."

    private val client = OkHttpClient.Builder()
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Tried in order after the chosen model when Google says it is overloaded. */
    private val FALLBACK_MODELS = listOf("gemini-flash-lite-latest", "gemini-flash-latest")

    private class Overloaded(message: String, val retry: Boolean = true) : IOException(message)

    /**
     * Asks [model]; on overload (HTTP 429/500/503) retries once, then tries the fallback models.
     * @throws IOException on network/API errors, with a message suitable for logs
     */
    /** What Gemini wants: words to say, or an app command (a TurboSuite hook) to run. */
    sealed interface Reply {
        class Text(val text: String) : Reply
        class AppCall(val command: String, val args: Map<String, String>) : Reply
    }

    /** The hook commands Gemini may call, as `key` = "app/id" with example sentences. */
    class Tool(val key: String, val examples: List<String>)

    suspend fun ask(
        apiKey: String,
        model: String,
        question: String,
        tools: List<Tool> = emptyList(),
        extraContext: String = "",
        onModelWorked: (String) -> Unit = {},
    ): Reply {
        var last: IOException? = null
        for (m in (listOf(model) + FALLBACK_MODELS).distinct()) {
            for (attempt in 0..1) {
                try {
                    return askOnce(apiKey, m, question, tools, extraContext).also { onModelWorked(m) }
                } catch (e: InterruptedIOException) {
                    // timeout: do not wait again on a slow model, try the next one
                    last = IOException("timeout ($m)", e)
                    break
                } catch (e: Overloaded) {
                    last = e
                    if (!e.retry) break
                    if (attempt == 0) delay(1000)
                }
            }
        }
        throw last ?: IOException("Gemini unavailable")
    }

    private suspend fun askOnce(apiKey: String, model: String, question: String, tools: List<Tool>, extraContext: String): Reply =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT + (if (extraContext.isEmpty()) "" else "\n\n" + extraContext))))
                )
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", question)))
                    )
                )
            if (tools.isNotEmpty()) body.put("tools", toolsJson(tools))
            val bodyText = body.toString()

            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(bodyText.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string() ?: ""
                if (response.code == 429 || response.code == 500 || response.code == 503) {
                    throw Overloaded("Gemini HTTP ${response.code} ($model): ${text.take(300)}")
                }
                if (response.code == 404) {
                    // model retired or unknown: move on to the next one without retrying
                    throw Overloaded("Gemini HTTP 404 ($model): ${text.take(300)}", retry = false)
                }
                if (!response.isSuccessful) {
                    throw IOException("Gemini HTTP ${response.code}: ${text.take(300)}")
                }
                val parts = JSONObject(text)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                for (i in 0 until parts.length()) {
                    val call = parts.getJSONObject(i).optJSONObject("functionCall") ?: continue
                    val args = call.optJSONObject("args") ?: JSONObject()
                    return@use Reply.AppCall(
                        args.optString("command"),
                        args.keys().asSequence().filter { it != "command" }
                            .associateWith { args.optString(it) },
                    )
                }
                Reply.Text(
                    (0 until parts.length())
                        .joinToString("") { parts.getJSONObject(it).optString("text") }
                        .trim()
                        .ifEmpty { throw IOException("Gemini returned an empty answer") }
                )
            }
        }

    /** One function, `run_app_command`, whose `command` is one of the installed apps' commands. */
    private fun toolsJson(tools: List<Tool>): JSONArray {
        val captureNames = tools.flatMap { t ->
            t.examples.flatMap { Regex("\\.(\\w+)\\.").findAll(it).map { m -> m.groupValues[1] }.toList() }
        }.distinct()
        val props = JSONObject().put(
            "command",
            JSONObject().put("type", "STRING").put("enum", JSONArray(tools.map { it.key }))
        )
        for (n in captureNames) {
            props.put(n, JSONObject().put("type", "STRING").put("description", "the $n, as spoken"))
        }
        val description = "Runs a command in one of the user's own apps. Use it ONLY when the user asks " +
            "for exactly what a command does, otherwise just answer. Commands:\n" +
            tools.joinToString("\n") { "${it.key}: ${it.examples.take(3).joinToString(" | ")}" }
        return JSONArray().put(
            JSONObject().put(
                "functionDeclarations",
                JSONArray().put(
                    JSONObject().put("name", "run_app_command").put("description", description)
                        .put("parameters", JSONObject().put("type", "OBJECT").put("properties", props)
                            .put("required", JSONArray().put("command")))
                )
            )
        )
    }
}
