package com.omnassist.app.network

import com.omnassist.app.data.AssistSettings
import com.omnassist.app.data.SettingsStore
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
    data class Ok(val text: String, val keyIndex: Int) : AssistResult()
    data class Err(val message: String) : AssistResult()
}

class AssistApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val proxyUrl: String = SettingsStore.PROXY_URL,
) {
    suspend fun assist(
        settings: AssistSettings,
        action: AssistAction,
        text: String,
        question: String? = null,
    ): AssistResult = withContext(Dispatchers.IO) {
        val keys = settings.apiKeys
        if (keys.isEmpty()) {
            return@withContext AssistResult.Err("NO_KEYS")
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

        val url = proxyUrl.trimEnd('/') + "/v1/assist"
        val bodyBytes = payload.toString().toRequestBody(JSON)
        val errors = mutableListOf<String>()

        keys.forEachIndexed { index, key ->
            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("X-Gemini-API-Key", key)
                .post(bodyBytes)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val result = JSONObject(body).optString("result").trim()
                        return@withContext if (result.isEmpty()) {
                            AssistResult.Err("EMPTY")
                        } else {
                            AssistResult.Ok(result, index)
                        }
                    }

                    val detail = runCatching {
                        JSONObject(body).optString("detail").ifBlank { body }
                    }.getOrDefault(body).ifBlank { "HTTP ${response.code}" }

                    val retryable = response.code == 429 || response.code == 502 ||
                        response.code == 503 || detail.contains("quota", true) ||
                        detail.contains("rate", true) || detail.contains("exhausted", true)

                    errors += "key${index + 1}: $detail"
                    if (!retryable && response.code != 401 && response.code != 403) {
                        // Non-key failure (validation etc.) — stop
                        if (response.code in 400..499 && response.code != 401 && response.code != 403 && response.code != 429) {
                            return@withContext AssistResult.Err(detail)
                        }
                    }
                    // 401/403/429/502 → try next key
                }
            } catch (e: Exception) {
                errors += "key${index + 1}: ${e.message ?: "network"}"
            }
        }

        AssistResult.Err(errors.lastOrNull() ?: "FAILED")
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
