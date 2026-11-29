package com.omnassist.app.data

import android.content.Context
import android.content.SharedPreferences

data class AssistSettings(
    val serverUrl: String,
    val apiKey: String,
    val sourceLang: String,
    val targetLang: String,
    val explainLang: String,
    val tone: String,
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(): AssistSettings = AssistSettings(
        serverUrl = prefs.getString(KEY_SERVER, DEFAULT_SERVER)?.trim().orEmpty()
            .ifBlank { DEFAULT_SERVER },
        apiKey = prefs.getString(KEY_API, "")?.trim().orEmpty(),
        sourceLang = prefs.getString(KEY_SOURCE, "auto") ?: "auto",
        targetLang = prefs.getString(KEY_TARGET, "English") ?: "English",
        explainLang = prefs.getString(KEY_EXPLAIN, "Persian") ?: "Persian",
        tone = prefs.getString(KEY_TONE, "casual") ?: "casual",
    )

    fun save(settings: AssistSettings) {
        prefs.edit()
            .putString(KEY_SERVER, settings.serverUrl.trim().trimEnd('/'))
            .putString(KEY_API, settings.apiKey.trim())
            .putString(KEY_SOURCE, settings.sourceLang.trim())
            .putString(KEY_TARGET, settings.targetLang.trim())
            .putString(KEY_EXPLAIN, settings.explainLang.trim())
            .putString(KEY_TONE, settings.tone.trim())
            .apply()
    }

    companion object {
        private const val PREFS = "omnassist_settings"
        private const val KEY_SERVER = "server_url"
        private const val KEY_API = "api_key"
        private const val KEY_SOURCE = "source_lang"
        private const val KEY_TARGET = "target_lang"
        private const val KEY_EXPLAIN = "explain_lang"
        private const val KEY_TONE = "tone"

        // Deployed OmniAssist proxy on this VPS. Emulator → use http://10.0.2.2:8787
        const val DEFAULT_SERVER = "http://141.11.45.43:8787"
    }
}

val LANGUAGE_OPTIONS = listOf(
    "auto",
    "Persian",
    "English",
    "Arabic",
    "Russian",
    "Turkish",
    "German",
    "French",
    "Spanish",
    "Italian",
    "Japanese",
    "Korean",
    "Chinese",
)

val TONE_OPTIONS = listOf(
    "casual",
    "friendly",
    "formal",
    "flirty",
    "neutral",
)
