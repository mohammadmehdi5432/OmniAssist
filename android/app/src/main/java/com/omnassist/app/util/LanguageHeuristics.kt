package com.omnassist.app.util

object LanguageHeuristics {

    private val masculinePronouns = Regex(
        """\b(he|him|his|himself)\b|他(?!们)""",
        RegexOption.IGNORE_CASE,
    )
    private val femininePronouns = Regex(
        """\b(she|her|hers|herself)\b|她(?!们)""",
        RegexOption.IGNORE_CASE,
    )
    private val anyGenderPronouns = Regex(
        """\b(he|she|him|her|his|hers|himself|herself)\b|[他她](?!们)""",
        RegexOption.IGNORE_CASE,
    )

    fun looksPersian(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\uFB50'..'\uFDFF' }

    fun looksChinese(text: String): Boolean =
        text.any { it in '\u4E00'..'\u9FFF' }

    fun looksEnglishLetters(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        val ascii = letters.count { it.code < 128 }
        return ascii * 2 >= letters.length && !looksPersian(text) && !looksChinese(text)
    }

    fun looksLikeLanguage(text: String, lang: String): Boolean = when {
        lang.equals("Persian", true) || lang.equals("Arabic", true) -> looksPersian(text)
        lang.contains("Chinese", true) -> looksChinese(text)
        lang.equals("English", true) -> looksEnglishLetters(text)
        else -> false
    }

    fun containsGenderPronouns(text: String): Boolean = anyGenderPronouns.containsMatchIn(text)

    /**
     * Infer referent gender from he/she (or 他/她).
     * Returns null when both (or neither) appear so the user can choose.
     */
    fun inferGender(text: String): String? {
        val hasM = masculinePronouns.containsMatchIn(text)
        val hasF = femininePronouns.containsMatchIn(text)
        return when {
            hasF && !hasM -> "feminine"
            hasM && !hasF -> "masculine"
            else -> null
        }
    }

    /**
     * Translate button: if the draft is already in the reading-target language,
     * send it to the reply language instead of polishing in-place.
     */
    fun resolveTranslateTarget(
        text: String,
        readingTarget: String,
        replyTarget: String,
    ): String {
        return if (looksLikeLanguage(text, readingTarget)) {
            if (replyTarget.equals(readingTarget, true)) "English" else replyTarget
        } else {
            readingTarget
        }
    }

    fun fingerprint(text: String): String =
        text.trim().lowercase().replace(Regex("""\s+"""), " ")
}
