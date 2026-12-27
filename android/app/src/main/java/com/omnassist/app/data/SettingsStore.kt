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
    /** true = HTTPS proxy; false = call Gemini API directly from the phone. */
    val useProxy: Boolean = true,
    /** true = always translate on-device with ML Kit offline models. */
    val offlineMode: Boolean = false,
    /** true = fall back to downloaded offline model if online translation fails. */
    val offlineFallback: Boolean = false,
    /** Language for the modal "→ Lang" outgoing button. */
    val replyTargetLang: String = "English",
    val lastContextOriginal: String = "",
    val lastContextTranslation: String = "",
    val lastAutoTranslateFingerprint: String = "",
) {
    val apiKeysText: String
        get() = apiKeys.joinToString("\n")
}

class SettingsStore(context: Context) {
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
        val ui = AppLocale.fromTag(prefs.getString(KEY_UI_LOCALE, "fa"))
        return AssistSettings(
            apiKeys = parseKeys(keysRaw),
            sourceLang = prefs.getString(KEY_SOURCE, "auto") ?: "auto",
            targetLang = prefs.getString(KEY_TARGET, null)
                ?: if (ui == AppLocale.PERSIAN) "Persian" else "English",
            explainLang = prefs.getString(KEY_EXPLAIN, "Persian") ?: "Persian",
            tone = prefs.getString(KEY_TONE, "casual") ?: "casual",
            uiLocale = ui,
            edgeEnabled = prefs.getBoolean(KEY_EDGE_ENABLED, false),
            useProxy = prefs.getBoolean(KEY_USE_PROXY, true),
            offlineMode = prefs.getBoolean(KEY_OFFLINE_MODE, false),
            offlineFallback = prefs.getBoolean(KEY_OFFLINE_FALLBACK, false),
            replyTargetLang = prefs.getString(KEY_REPLY_TARGET, "English") ?: "English",
            lastContextOriginal = prefs.getString(KEY_CTX_ORIG, "") ?: "",
            lastContextTranslation = prefs.getString(KEY_CTX_TRANS, "") ?: "",
            lastAutoTranslateFingerprint = prefs.getString(KEY_LAST_AUTO_FP, "") ?: "",
        )
    }

    fun save(settings: AssistSettings) {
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
            .putBoolean(KEY_USE_PROXY, settings.useProxy)
            .putBoolean(KEY_OFFLINE_MODE, settings.offlineMode)
            .putBoolean(KEY_OFFLINE_FALLBACK, settings.offlineFallback)
            .putString(KEY_REPLY_TARGET, settings.replyTargetLang.trim())
            .putString(KEY_CTX_ORIG, settings.lastContextOriginal)
            .putString(KEY_CTX_TRANS, settings.lastContextTranslation)
            .putString(KEY_LAST_AUTO_FP, settings.lastAutoTranslateFingerprint)
            .commit()
    }

    fun setEdgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EDGE_ENABLED, enabled).commit()
    }

    fun setUseProxy(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_PROXY, enabled).commit()
    }

    fun setOfflineMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_MODE, enabled).commit()
    }

    fun setOfflineFallback(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_FALLBACK, enabled).commit()
    }

    fun setReplyTargetLang(lang: String) {
        prefs.edit().putString(KEY_REPLY_TARGET, lang.trim()).commit()
    }

    fun rememberTranslationContext(original: String, translation: String) {
        prefs.edit()
            .putString(KEY_CTX_ORIG, original.trim())
            .putString(KEY_CTX_TRANS, translation.trim())
            .commit()
    }

    fun rememberAutoTranslateFingerprint(fp: String) {
        prefs.edit().putString(KEY_LAST_AUTO_FP, fp).commit()
    }

    companion object {
        const val PROXY_URL = "https://omnilingo.torobpulse.ir"
        const val GEMINI_DIRECT_MODEL = "gemini-3.5-flash-lite"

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
        private const val KEY_USE_PROXY = "use_proxy"
        private const val KEY_OFFLINE_MODE = "offline_mode"
        private const val KEY_OFFLINE_FALLBACK = "offline_fallback"
        private const val KEY_REPLY_TARGET = "reply_target_lang"
        private const val KEY_CTX_ORIG = "ctx_original"
        private const val KEY_CTX_TRANS = "ctx_translation"
        private const val KEY_LAST_AUTO_FP = "last_auto_fp"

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

/** Languages shown in the overlay "→ Lang" dropdown. */
val REPLY_LANG_OPTIONS = listOf(
    "Persian",
    "English",
    "Chinese (Simplified)",
    "Chinese (Traditional)",
)

val TONE_OPTIONS = listOf(
    "casual",
    "friendly",
    "formal",
    "flirty",
    "neutral",
)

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

fun shortLangLabel(value: String): String = when (value) {
    "Persian" -> "FA"
    "English" -> "EN"
    "Chinese (Simplified)" -> "简"
    "Chinese (Traditional)" -> "繁"
    else -> value.take(2).uppercase()
}
