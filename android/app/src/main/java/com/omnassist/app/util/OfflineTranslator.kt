package com.omnassist.app.util

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device offline translation powered by Google ML Kit. */
object OfflineTranslator {

    sealed class Outcome {
        data class Ok(val text: String) : Outcome()
        data class Err(val reason: String) : Outcome()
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

    suspend fun detectLanguageCode(text: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val identifier = LanguageIdentification.getClient()
            val code = try {
                identifier.identifyLanguage(text).awaitTask()
            } finally {
                identifier.close()
            }
            if (code == "und") null else TranslateLanguage.fromLanguageTag(code)
        }.getOrNull()
    }

    suspend fun isModelDownloaded(langOrCode: String): Boolean = withContext(Dispatchers.IO) {
        val code = mlKitCode(langOrCode) ?: TranslateLanguage.fromLanguageTag(langOrCode) ?: return@withContext false
        runCatching {
            val model = TranslateRemoteModel.Builder(code).build()
            RemoteModelManager.getInstance().isModelDownloaded(model).awaitTask()
        }.getOrDefault(false)
    }

    suspend fun downloadModel(lang: String): Result<Unit> = withContext(Dispatchers.IO) {
        val code = mlKitCode(lang)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported language: $lang"))
        runCatching {
            val model = TranslateRemoteModel.Builder(code).build()
            val conditions = DownloadConditions.Builder().build()
            RemoteModelManager.getInstance().download(model, conditions).awaitTask()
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
            detectLanguageCode(clean)
                ?: inferFallbackSource(clean, tgtCode)
        } else {
            mlKitCode(sourceLang) ?: inferFallbackSource(clean, tgtCode)
        }

        if (srcCode == tgtCode) {
            return@withContext Outcome.Ok(clean)
        }

        if (!allowDownload) {
            val srcOk = isModelDownloaded(srcCode)
            val tgtOk = isModelDownloaded(tgtCode)
            if (!srcOk || !tgtOk) {
                return@withContext Outcome.Err("MODEL_MISSING")
            }
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(srcCode)
            .setTargetLanguage(tgtCode)
            .build()
        val translator = Translation.getClient(options)
        try {
            if (allowDownload) {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitTask()
            }
            val translated = translator.translate(clean).awaitTask().trim()
            if (translated.isEmpty()) Outcome.Err("EMPTY") else Outcome.Ok(translated)
        } catch (e: Exception) {
            Outcome.Err(e.message ?: "OFFLINE_FAILED")
        } finally {
            runCatching { translator.close() }
        }
    }

    private fun inferFallbackSource(text: String, targetCode: String): String {
        val hasPersianArabic = text.any { it in '\u0600'..'\u06FF' }
        val hasCjk = text.any { it.code in 0x4E00..0x9FFF }
        return when {
            hasCjk && targetCode != TranslateLanguage.CHINESE -> TranslateLanguage.CHINESE
            hasPersianArabic && targetCode != TranslateLanguage.PERSIAN -> TranslateLanguage.PERSIAN
            targetCode != TranslateLanguage.ENGLISH -> TranslateLanguage.ENGLISH
            else -> TranslateLanguage.PERSIAN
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
