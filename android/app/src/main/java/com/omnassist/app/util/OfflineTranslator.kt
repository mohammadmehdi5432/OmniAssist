package com.omnassist.app.util

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Fast, cached on-device offline translation powered by Google ML Kit. */
object OfflineTranslator {

    sealed class Outcome {
        data class Ok(val text: String) : Outcome()
        data class Err(val reason: String) : Outcome()
    }

    // Keep translators warm so offline translation is near-instant instead of reloading models every time.
    private val translatorCache = ConcurrentHashMap<String, Translator>()
    private val downloadedCodes = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var languageIdentifier: LanguageIdentifier? = null

    private fun identifier(): LanguageIdentifier =
        languageIdentifier ?: synchronized(this) {
            languageIdentifier ?: LanguageIdentification.getClient().also { languageIdentifier = it }
        }

    private fun getTranslator(srcCode: String, tgtCode: String): Translator {
        val key = "$srcCode->$tgtCode"
        return translatorCache.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(srcCode)
                .setTargetLanguage(tgtCode)
                .build()
            Translation.getClient(options)
        }
    }

    fun mlKitCode(lang: String): String? = when (lang) {
        "Persian" -> TranslateLanguage.PERSIAN
        "English" -> TranslateLanguage.ENGLISH
        "Chinese (Simplified)" -> TranslateLanguage.CHINESE
        "Chinese (Traditional)" -> TranslateLanguage.CHINESE
        "Arabic" -> TranslateLanguage.ARABIC
        "Russian" -> TranslateLanguage.RUSSIAN
        "Turkish" -> TranslateLanguage.TURKISH
        "German" -> TranslateLanguage.GERMAN
        "French" -> TranslateLanguage.FRENCH
        "Spanish" -> TranslateLanguage.SPANISH
        "Italian" -> TranslateLanguage.ITALIAN
        "Japanese" -> TranslateLanguage.JAPANESE
        "Korean" -> TranslateLanguage.KOREAN
        else -> null
    }

    /** Fast local script detection avoids invoking ML Kit LanguageID for obvious scripts. */
    private fun inferScriptFast(text: String): String? {
        var cjk = 0
        var hiraganaKatakana = 0
        var hangul = 0
        var persianSpecific = 0
        var arabicScript = 0
        var cyrillic = 0
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x3040..0x30FF -> hiraganaKatakana++
                code in 0xAC00..0xD7AF -> hangul++
                code in 0x4E00..0x9FFF -> cjk++
                ch == 'پ' || ch == 'چ' || ch == 'ژ' || ch == 'گ' || ch == 'ی' || ch == 'ک' -> {
                    persianSpecific++
                    arabicScript++
                }
                code in 0x0600..0x06FF -> arabicScript++
                code in 0x0400..0x04FF -> cyrillic++
            }
        }
        return when {
            hiraganaKatakana > 0 -> TranslateLanguage.JAPANESE
            hangul > 0 -> TranslateLanguage.KOREAN
            cjk > 0 -> TranslateLanguage.CHINESE
            persianSpecific > 0 -> TranslateLanguage.PERSIAN
            arabicScript > 0 -> TranslateLanguage.PERSIAN
            cyrillic > 0 -> TranslateLanguage.RUSSIAN
            else -> null
        }
    }

    suspend fun detectLanguageCode(text: String): String? = withContext(Dispatchers.IO) {
        inferScriptFast(text)?.let { return@withContext it }
        runCatching {
            val code = identifier().identifyLanguage(text).awaitTask()
            if (code == "und") null else TranslateLanguage.fromLanguageTag(code)
        }.getOrNull()
    }

    suspend fun isModelDownloaded(langOrCode: String): Boolean = withContext(Dispatchers.IO) {
        val code = mlKitCode(langOrCode)
            ?: TranslateLanguage.fromLanguageTag(langOrCode)
            ?: return@withContext false
        if (code in downloadedCodes) return@withContext true
        val ok = runCatching {
            val model = TranslateRemoteModel.Builder(code).build()
            RemoteModelManager.getInstance().isModelDownloaded(model).awaitTask()
        }.getOrDefault(false)
        if (ok) downloadedCodes.add(code)
        ok
    }

    suspend fun downloadModel(lang: String): Result<Unit> = withContext(Dispatchers.IO) {
        val code = mlKitCode(lang)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported language: $lang"))
        if (code in downloadedCodes) return@withContext Result.success(Unit)
        runCatching {
            val model = TranslateRemoteModel.Builder(code).build()
            val conditions = DownloadConditions.Builder().build()
            RemoteModelManager.getInstance().download(model, conditions).awaitTask()
            downloadedCodes.add(code)
            Unit
        }
    }

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        allowDownload: Boolean = true,
    ): Outcome = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Outcome.Err("EMPTY")

        val tgtCode = mlKitCode(targetLang) ?: return@withContext Outcome.Err("UNSUPPORTED")
        val srcCode = if (sourceLang.equals("auto", ignoreCase = true) || sourceLang.isBlank()) {
            detectLanguageCode(clean) ?: inferFallbackSource(clean, tgtCode)
        } else {
            mlKitCode(sourceLang) ?: inferFallbackSource(clean, tgtCode)
        }

        if (srcCode == tgtCode) {
            return@withContext Outcome.Ok(clean)
        }

        val translator = getTranslator(srcCode, tgtCode)

        // Fast path: if already downloaded, translate immediately with zero network check.
        val bothCached = srcCode in downloadedCodes && tgtCode in downloadedCodes
        if (bothCached) {
            try {
                val translated = translator.translate(clean).awaitTask().trim()
                return@withContext if (translated.isEmpty()) Outcome.Err("EMPTY") else Outcome.Ok(translated)
            } catch (_: Exception) {
                downloadedCodes.remove(srcCode)
                downloadedCodes.remove(tgtCode)
            }
        }

        // Second fast path: check local model manager directly without calling downloadModelIfNeeded.
        val srcOk = isModelDownloaded(srcCode)
        val tgtOk = isModelDownloaded(tgtCode)
        if (srcOk && tgtOk) {
            try {
                val translated = translator.translate(clean).awaitTask().trim()
                return@withContext if (translated.isEmpty()) Outcome.Err("EMPTY") else Outcome.Ok(translated)
            } catch (e: Exception) {
                return@withContext Outcome.Err(e.message ?: "OFFLINE_FAILED")
            }
        }

        if (!allowDownload) {
            return@withContext Outcome.Err("MODEL_MISSING")
        }

        // Slow path (first time only): download the missing model(s), then cache them.
        return@withContext try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitTask()
            downloadedCodes.add(srcCode)
            downloadedCodes.add(tgtCode)
            val translated = translator.translate(clean).awaitTask().trim()
            if (translated.isEmpty()) Outcome.Err("EMPTY") else Outcome.Ok(translated)
        } catch (e: Exception) {
            Outcome.Err(e.message ?: "OFFLINE_FAILED")
        }
    }

    private fun inferFallbackSource(text: String, targetCode: String): String {
        val fast = inferScriptFast(text)
        if (fast != null && fast != targetCode) return fast
        return if (targetCode != TranslateLanguage.ENGLISH) {
            TranslateLanguage.ENGLISH
        } else {
            TranslateLanguage.PERSIAN
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
