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

/** Lightweight wrapper around Android TextToSpeech for hearing translated pronunciation. */
class TtsHelper(
    context: Context,
    private val onStateChanged: (speaking: Boolean) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingSpeak: Triple<String, String, Float>? = null

    @Volatile
    var isSpeaking: Boolean = false
        private set

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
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
                    pendingSpeak = null
                    mainHandler.post {
                        Toast.makeText(
                            appContext,
                            appContext.getString(R.string.tts_unavailable),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }
    }

    fun toggle(text: String, lang: String, rate: Float = 0.78f) {
        if (isSpeaking) {
            stop()
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!ready) {
            pendingSpeak = Triple(clean, lang, rate)
            return
        }
        speakInternal(clean, lang, rate)
    }

    private fun speakInternal(text: String, lang: String, rate: Float) {
        val engine = tts ?: return
        val locale = localeFor(lang)
        val availability = engine.setLanguage(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA ||
            availability == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            // Try language-only fallback (e.g. en instead of en-US).
            val fallbackLocale = Locale(locale.language)
            val fallbackStatus = engine.setLanguage(fallbackLocale)
            if (fallbackStatus == TextToSpeech.LANG_MISSING_DATA ||
                fallbackStatus == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.tts_lang_missing, lang),
                    Toast.LENGTH_SHORT,
                ).show()
                return
            }
        }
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
