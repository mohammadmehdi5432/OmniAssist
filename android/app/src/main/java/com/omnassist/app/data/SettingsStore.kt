package com.omnassist.app.data

import android.content.Context
import android.content.SharedPreferences

enum class AppLocale(val tag: String) {
    ENGLISH("en"),
    PERSIAN("fa"),
    ZH_HANS("zh-CN"),
    ZH_HANT("zh-TW"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLocale =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
    }
}

data class AssistSettings(
    val apiKeys: List<String>,
    val sourceLang: String,
    val targetLang: String,
    val explainLang: String,
    val tone: String,
    val uiLocale: AppLocale,
    val edgeEnabled: Boolean,
) {
    val apiKeysText: String
        get() = apiKeys.joinToString("\n")
}

class SettingsStore(context: Context) {
    // Always use applicationContext so Activity / Service / Application share one prefs file.
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(): AssistSettings {
        val migrated = prefs.getString(KEY_API_KEYS, null)
        val legacy = prefs.getString(KEY_API_LEGACY, "")?.trim().orEmpty()
        val keysRaw = when {
            !migrated.isNullOrBlank() -> migrated
            legacy.isNotBlank() -> legacy
            else -> ""
        }
        return AssistSettings(
            apiKeys = parseKeys(keysRaw),
            sourceLang = prefs.getString(KEY_SOURCE, "auto") ?: "auto",
            // Default target follows UI locale so Persian UI → translate into Persian.
            targetLang = prefs.getString(KEY_TARGET, null)
                ?: if (AppLocale.fromTag(prefs.getString(KEY_UI_LOCALE, "fa")) == AppLocale.PERSIAN) {
                    "Persian"
                } else {
                    "English"
                },
            explainLang = prefs.getString(KEY_EXPLAIN, "Persian") ?: "Persian",
            tone = prefs.getString(KEY_TONE, "casual") ?: "casual",
            uiLocale = AppLocale.fromTag(prefs.getString(KEY_UI_LOCALE, "fa")),
            edgeEnabled = prefs.getBoolean(KEY_EDGE_ENABLED, false),
        )
    }

    fun save(settings: AssistSettings) {
        // commit() so EdgeHandleService sees keys immediately after Save.
        prefs.edit()
            .putString(KEY_API_KEYS, settings.apiKeys.joinToString("\n"))
            .remove(KEY_API_LEGACY)
            .remove(KEY_SERVER)
            .putString(KEY_SOURCE, settings.sourceLang.trim())
            .putString(KEY_TARGET, settings.targetLang.trim())
            .putString(KEY_EXPLAIN, settings.explainLang.trim())
            .putString(KEY_TONE, settings.tone.trim())
            .putString(KEY_UI_LOCALE, settings.uiLocale.tag)
            .putBoolean(KEY_EDGE_ENABLED, settings.edgeEnabled)
            .commit()
    }

    fun setEdgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EDGE_ENABLED, enabled).commit()
    }

    companion object {
        /** Hardcoded proxy — not shown in UI. */
        const val PROXY_URL = "https://omnilingo.torobpulse.ir"

        private const val PREFS = "omnassist_settings"
        private const val KEY_SERVER = "server_url"
        private const val KEY_API_LEGACY = "api_key"
        private const val KEY_API_KEYS = "api_keys"
        private const val KEY_SOURCE = "source_lang"
        private const val KEY_TARGET = "target_lang"
        private const val KEY_EXPLAIN = "explain_lang"
        private const val KEY_TONE = "tone"
        private const val KEY_UI_LOCALE = "ui_locale"
        private const val KEY_EDGE_ENABLED = "edge_enabled"

        fun parseKeys(raw: String): List<String> =
            raw.lineSequence()
                .flatMap { it.split(',', ';') }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()
    }
}

val LANGUAGE_OPTIONS = listOf(
    "auto",
    "Persian",
    "English",
    "Chinese (Simplified)",
    "Chinese (Traditional)",
    "Arabic",
    "Russian",
    "Turkish",
    "German",
    "French",
    "Spanish",
    "Italian",
    "Japanese",
    "Korean",
)

val TONE_OPTIONS = listOf(
    "casual",
    "friendly",
    "formal",
    "flirty",
    "neutral",
)

/** Stable API values → string resource for UI labels. */
fun languageLabelRes(value: String): Int = when (value) {
    "auto" -> com.omnassist.app.R.string.lang_auto
    "Persian" -> com.omnassist.app.R.string.lang_persian
    "English" -> com.omnassist.app.R.string.lang_english
    "Chinese (Simplified)" -> com.omnassist.app.R.string.lang_zh_hans
    "Chinese (Traditional)" -> com.omnassist.app.R.string.lang_zh_hant
    "Arabic" -> com.omnassist.app.R.string.lang_arabic
    "Russian" -> com.omnassist.app.R.string.lang_russian
    "Turkish" -> com.omnassist.app.R.string.lang_turkish
    "German" -> com.omnassist.app.R.string.lang_german
    "French" -> com.omnassist.app.R.string.lang_french
    "Spanish" -> com.omnassist.app.R.string.lang_spanish
    "Italian" -> com.omnassist.app.R.string.lang_italian
    "Japanese" -> com.omnassist.app.R.string.lang_japanese
    "Korean" -> com.omnassist.app.R.string.lang_korean
    else -> com.omnassist.app.R.string.lang_english
}

/** Wikipedia Commons flag PNGs bundled as drawables. */
fun languageFlagRes(value: String): Int = when (value) {
    "auto" -> com.omnassist.app.R.drawable.flag_un
    "Persian" -> com.omnassist.app.R.drawable.flag_ir
    "English" -> com.omnassist.app.R.drawable.flag_gb
    "Chinese (Simplified)" -> com.omnassist.app.R.drawable.flag_cn
    "Chinese (Traditional)" -> com.omnassist.app.R.drawable.flag_tw
    "Arabic" -> com.omnassist.app.R.drawable.flag_sa
    "Russian" -> com.omnassist.app.R.drawable.flag_ru
    "Turkish" -> com.omnassist.app.R.drawable.flag_tr
    "German" -> com.omnassist.app.R.drawable.flag_de
    "French" -> com.omnassist.app.R.drawable.flag_fr
    "Spanish" -> com.omnassist.app.R.drawable.flag_es
    "Italian" -> com.omnassist.app.R.drawable.flag_it
    "Japanese" -> com.omnassist.app.R.drawable.flag_jp
    "Korean" -> com.omnassist.app.R.drawable.flag_kr
    else -> com.omnassist.app.R.drawable.flag_un
}

fun appLocaleFlagRes(locale: AppLocale): Int = when (locale) {
    AppLocale.ENGLISH -> com.omnassist.app.R.drawable.flag_gb
    AppLocale.PERSIAN -> com.omnassist.app.R.drawable.flag_ir
    AppLocale.ZH_HANS -> com.omnassist.app.R.drawable.flag_cn
    AppLocale.ZH_HANT -> com.omnassist.app.R.drawable.flag_tw
}

fun toneLabelRes(value: String): Int = when (value) {
    "casual" -> com.omnassist.app.R.string.tone_casual
    "friendly" -> com.omnassist.app.R.string.tone_friendly
    "formal" -> com.omnassist.app.R.string.tone_formal
    "flirty" -> com.omnassist.app.R.string.tone_flirty
    "neutral" -> com.omnassist.app.R.string.tone_neutral
    else -> com.omnassist.app.R.string.tone_casual
}
