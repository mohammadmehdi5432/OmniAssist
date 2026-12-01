package com.omnassist.app.network

import com.omnassist.app.data.AssistSettings
import com.omnassist.app.data.SettingsStore
import com.omnassist.app.util.PromptBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class AssistAction(val apiValue: String) {
    TRANSLATE("translate"),
    EXPLAIN("explain"),
    ASK("ask"),
}

sealed class AssistResult {
    data class Ok(val text: String, val keyIndex: Int) : AssistResult()
    data class Err(val code: String) : AssistResult()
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
        context: String? = null,
        gender: String? = null,
    ): AssistResult = withContext(Dispatchers.IO) {
        val keys = settings.apiKeys
        if (keys.isEmpty()) return@withContext AssistResult.Err("NO_KEYS")

        if (settings.useProxy) {
            proxyAssist(settings, action, text, question, context, gender, keys)
        } else {
            directAssist(settings, action, text, question, context, gender, keys)
        }
    }

    private fun proxyAssist(
        settings: AssistSettings,
        action: AssistAction,
        text: String,
        question: String?,
        context: String?,
        gender: String?,
        keys: List<String>,
    ): AssistResult {
        val payload = JSONObject()
            .put("action", action.apiValue)
            .put("text", text)
            .put("source_lang", settings.sourceLang)
            .put("target_lang", settings.targetLang)
            .put("explain_lang", settings.explainLang)
            .put("tone", settings.tone)
        if (!question.isNullOrBlank()) payload.put("question", question)
        if (!context.isNullOrBlank()) payload.put("context", context)
        if (!gender.isNullOrBlank()) payload.put("gender", gender)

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
                        return if (result.isEmpty()) {
                            AssistResult.Err("EMPTY")
                        } else {
                            AssistResult.Ok(result, index)
                        }
                    }

                    val detail = runCatching {
                        JSONObject(body).optString("detail").ifBlank { body }
                    }.getOrDefault(body)

                    val code = mapHttpToCode(response.code, detail)
                    errors += code
                    if (code == "ERR_INVALID_KEY" || code == "ERR_QUOTA") {
                        // try next key
                    } else if (response.code in 400..499 && response.code != 429) {
                        return AssistResult.Err(code)
                    }
                }
            } catch (_: Exception) {
                errors += "ERR_NETWORK"
            }
        }

        return AssistResult.Err(errors.lastOrNull() ?: "FAILED")
    }

    private fun directAssist(
        settings: AssistSettings,
        action: AssistAction,
        text: String,
        question: String?,
        context: String?,
        gender: String?,
        keys: List<String>,
    ): AssistResult {
        val (system, user) = when (action) {
            AssistAction.TRANSLATE -> PromptBuilder.translate(
                text = text,
                sourceLang = settings.sourceLang,
                targetLang = settings.targetLang,
                tone = settings.tone,
                context = context,
                gender = gender,
            )
            AssistAction.EXPLAIN -> PromptBuilder.explain(
                text = text,
                explainLang = settings.explainLang,
                sourceLang = settings.sourceLang.takeIf { it != "auto" },
            )
            AssistAction.ASK -> {
                if (question.isNullOrBlank()) return AssistResult.Err("ERR_QUESTION_REQUIRED")
                PromptBuilder.ask(
                    text = text,
                    question = question,
                    replyLang = settings.explainLang,
                    targetLang = settings.targetLang,
                )
            }
        }

        val errors = mutableListOf<String>()
        keys.forEachIndexed { index, key ->
            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    "${SettingsStore.GEMINI_DIRECT_MODEL}:generateContent?key=$key"
            val payload = JSONObject()
                .put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))),
                )
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", user))),
                    ),
                )
                .put(
                    "generationConfig",
                    JSONObject().put("temperature", 0.2),
                )

            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON))
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val result = extractGeminiText(body)
                        return if (result.isEmpty()) {
                            AssistResult.Err("EMPTY")
                        } else {
                            AssistResult.Ok(result, index)
                        }
                    }
                    val code = mapHttpToCode(response.code, body)
                    errors += code
                    if (code != "ERR_INVALID_KEY" && code != "ERR_QUOTA" &&
                        response.code in 400..499 && response.code != 429
                    ) {
                        return AssistResult.Err(code)
                    }
                }
            } catch (_: Exception) {
                errors += "ERR_NETWORK"
            }
        }
        return AssistResult.Err(errors.lastOrNull() ?: "FAILED")
    }

    private fun extractGeminiText(body: String): String {
        return runCatching {
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text"))
                }
            }.trim()
        }.getOrDefault("")
    }

    private fun mapHttpToCode(code: Int, detail: String): String {
        val d = detail.lowercase()
        return when {
            detail.startsWith("ERR_") -> detail.trim()
            code == 401 || code == 403 || "api key" in d || "permission" in d || "invalid" in d ->
                "ERR_INVALID_KEY"
            code == 429 || "quota" in d || "rate" in d || "exhausted" in d -> "ERR_QUOTA"
            "timeout" in d -> "ERR_TIMEOUT"
            "blocked" in d || "safety" in d -> "ERR_BLOCKED"
            code >= 500 -> "ERR_SERVER"
            code in 400..499 -> "ERR_PROVIDER"
            else -> "FAILED"
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
