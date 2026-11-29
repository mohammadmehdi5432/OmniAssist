package com.omnassist.app.network

import com.omnassist.app.data.AssistSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class AssistAction(val apiValue: String) {
    TRANSLATE("translate"),
    EXPLAIN("explain"),
    ASK("ask"),
}

sealed class AssistResult {
    data class Ok(val text: String) : AssistResult()
    data class Err(val message: String) : AssistResult()
}

class AssistApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun assist(
        settings: AssistSettings,
        action: AssistAction,
        text: String,
        question: String? = null,
    ): AssistResult = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            return@withContext AssistResult.Err("Set your Gemini API key in OmniAssist settings.")
        }
        if (settings.serverUrl.isBlank()) {
            return@withContext AssistResult.Err("Set the proxy server URL in settings.")
        }

        val payload = JSONObject()
            .put("action", action.apiValue)
            .put("text", text)
            .put("source_lang", settings.sourceLang)
            .put("target_lang", settings.targetLang)
            .put("explain_lang", settings.explainLang)
            .put("tone", settings.tone)
        if (!question.isNullOrBlank()) {
            payload.put("question", question)
        }

        val url = settings.serverUrl.trimEnd('/') + "/v1/assist"
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("X-Gemini-API-Key", settings.apiKey)
            .post(payload.toString().toRequestBody(JSON))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(body).optString("detail").ifBlank { body }
                    }.getOrDefault(body)
                    return@withContext AssistResult.Err(
                        detail.ifBlank { "HTTP ${response.code}" },
                    )
                }
                val result = JSONObject(body).optString("result").trim()
                if (result.isEmpty()) {
                    AssistResult.Err("Empty response from server.")
                } else {
                    AssistResult.Ok(result)
                }
            }
        } catch (e: Exception) {
            AssistResult.Err(e.message ?: "Network error")
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
