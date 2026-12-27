package com.omnassist.app.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import com.omnassist.app.R
import java.util.Locale
import java.util.UUID

/** Wrapper around Android TextToSpeech with script-aware locale selection and clear learning pace. */
class TtsHelper(
    context: Context,
    private val onStateChanged: (speaking: Boolean) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var initFailed = false
    private var pendingSpeak: Triple<String, String, Float>? = null

    @Volatile
    var isSpeaking: Boolean = false
        private set

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    initFailed = false
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            setSpeaking(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            setSpeaking(false)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            setSpeaking(false)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            setSpeaking(false)
                        }
                    })
                    pendingSpeak?.let { (text, lang, rate) ->
                        pendingSpeak = null
                        mainHandler.post { speakInternal(text, lang, rate) }
                    }
                } else {
                    ready = false
                    initFailed = true
                    pendingSpeak = null
                }
            }
        }.onFailure {
            initFailed = true
        }
    }

    fun toggle(text: String, lang: String, rate: Float = DEFAULT_RATE) {
        if (isSpeaking) {
            stop()
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (initFailed) {
            Toast.makeText(
                appContext,
                appContext.getString(R.string.tts_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        if (!ready) {
            pendingSpeak = Triple(clean, lang, rate)
            return
        }
        speakInternal(clean, lang, rate)
    }

    private fun speakInternal(text: String, langHint: String, rate: Float) {
        val engine = tts ?: return
        val resolvedLang = detectSpokenLang(text, langHint)
        val locale = localeFor(resolvedLang)

        var availability = engine.setLanguage(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA ||
            availability == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            val fallbackLocale = Locale(locale.language)
            availability = engine.setLanguage(fallbackLocale)
            if (availability == TextToSpeech.LANG_MISSING_DATA ||
                availability == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.tts_lang_missing, resolvedLang),
                    Toast.LENGTH_SHORT,
                ).show()
                return
            }
        }

        // Apply pitch and rate AFTER setLanguage (some OEM engines reset them on language change).
        engine.setPitch(1.0f)
        engine.setSpeechRate(rate)

        val id = UUID.randomUUID().toString()
        setSpeaking(true)
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (res == TextToSpeech.ERROR) {
            setSpeaking(false)
            Toast.makeText(
                appContext,
                appContext.getString(R.string.tts_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
        setSpeaking(false)
    }

    fun release() {
        stop()
        runCatching {
            tts?.shutdown()
            tts = null
        }
        ready = false
        pendingSpeak = null
    }

    private fun setSpeaking(speaking: Boolean) {
        isSpeaking = speaking
        mainHandler.post { onStateChanged(speaking) }
    }

    companion object {
        const val DEFAULT_RATE = 0.75f

        /** Prefer the actual script of the text so English/Chinese/Persian are never read with the wrong voice. */
        private fun detectSpokenLang(text: String, hint: String): String {
            var hiragana = 0
            var hangul = 0
            var cjk = 0
            var persianArabic = 0
            var cyrillic = 0
            var latin = 0
            for (ch in text) {
                val c = ch.code
                when {
                    c in 0x3040..0x30FF -> hiragana++
                    c in 0xAC00..0xD7AF -> hangul++
                    c in 0x4E00..0x9FFF -> cjk++
                    c in 0x0600..0x06FF -> persianArabic++
                    c in 0x0400..0x04FF -> cyrillic++
                    ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
                }
            }
            return when {
                hiragana > 0 -> "Japanese"
                hangul > 0 -> "Korean"
                cjk > 0 -> if (hint == "Chinese (Traditional)") hint else "Chinese (Simplified)"
                persianArabic > 0 -> if (hint == "Arabic") "Arabic" else "Persian"
                cyrillic > 0 -> "Russian"
                latin > 0 && (
                    hint == "Persian" || hint == "Arabic" ||
                        hint.startsWith("Chinese") || hint == "Japanese" ||
                        hint == "Korean" || hint == "Russian"
                    ) -> "English"
                else -> hint
            }
        }

        fun localeFor(lang: String): Locale = when (lang) {
            "Persian" -> Locale("fa", "IR")
            "English" -> Locale.US
            "Chinese (Simplified)" -> Locale.SIMPLIFIED_CHINESE
            "Chinese (Traditional)" -> Locale.TRADITIONAL_CHINESE
            "Arabic" -> Locale("ar")
            "Russian" -> Locale("ru", "RU")
            "Turkish" -> Locale("tr", "TR")
            "German" -> Locale.GERMAN
            "French" -> Locale.FRENCH
            "Spanish" -> Locale("es", "ES")
            "Italian" -> Locale.ITALIAN
            "Japanese" -> Locale.JAPANESE
            "Korean" -> Locale.KOREAN
            else -> Locale.US
        }
    }
}
