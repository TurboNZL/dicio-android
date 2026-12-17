package org.stypox.dicio.skills.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Minimal client for the Google Gemini `generateContent` REST API (free tier available with an
 * API key from https://aistudio.google.com/apikey).
 */
object GeminiClient {
    const val DEFAULT_MODEL = "gemini-flash-latest"

    private const val SYSTEM_PROMPT =
        "You are a voice assistant. Your answer will be read aloud, so reply in at most three " +
        "short sentences of plain text, with no markdown, lists, emojis or URLs. " +
        "Reply in the same language as the question."

    private val client = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    /** @throws IOException on network/API errors, with a message suitable for logs */
    suspend fun ask(apiKey: String, model: String, question: String): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
                )
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", question)))
                    )
                )
                .toString()

            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    throw IOException("Gemini HTTP ${response.code}: ${text.take(300)}")
                }
                val parts = JSONObject(text)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                (0 until parts.length())
                    .joinToString("") { parts.getJSONObject(it).optString("text") }
                    .trim()
                    .ifEmpty { throw IOException("Gemini returned an empty answer") }
            }
        }
}
