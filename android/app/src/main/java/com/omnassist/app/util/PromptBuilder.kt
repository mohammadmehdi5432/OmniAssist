package com.omnassist.app.util

/** Mirrors backend prompts for direct-to-Gemini mode. */
object PromptBuilder {

    private fun isChinese(target: String) =
        target.contains("Chinese", ignoreCase = true) || target.contains("中文")

    private fun isPersian(target: String) =
        target.contains("Persian", ignoreCase = true) ||
            target.contains("Farsi", ignoreCase = true) ||
            target.contains("فارسی")

    private fun isArabic(target: String) =
        target.contains("Arabic", ignoreCase = true)

    private fun scriptGuard(targetLang: String): String = when {
        isPersian(targetLang) ->
            "Script lock: Perso-Arabic فارسی only. Forbidden: Chinese characters, Latin English sentences."
        isChinese(targetLang) ->
            "Script lock: Chinese only for the message body. Forbidden: Persian/Arabic paragraphs, full English sentences."
        targetLang.equals("English", true) ->
            "Script lock: English (Latin) only. Forbidden: Chinese characters, Persian/Arabic script."
        isArabic(targetLang) ->
            "Script lock: Arabic script only. Forbidden: Chinese characters, English sentences."
        else ->
            "Script lock: write only in $targetLang. Do not mix another language's script."
    }

    private fun genderBlock(gender: String?, targetLang: String): String? {
        val g = gender?.lowercase() ?: return null
        val feminine = g in setOf("feminine", "female", "f")
        val masculine = g in setOf("masculine", "male", "m")
        if (!feminine && !masculine) return null

        val label = if (feminine) "FEMININE (she/her)" else "MASCULINE (he/him)"
        val detail = when {
            isChinese(targetLang) ->
                if (feminine) "Use 她 / 她们. Never 他 for this person."
                else "Use 他 / 他们. Never 她 for this person."
            isArabic(targetLang) ->
                if (feminine) "Feminine agreement (هي، ذهبت، …)."
                else "Masculine agreement (هو، ذهب، …)."
            isPersian(targetLang) ->
                if (feminine) "Treat as female (دختر / خانم where natural)."
                else "Treat as male (پسر / آقا where natural)."
            else ->
                if (feminine) "Use she/her/hers (not he/him/his) for the third-person referent."
                else "Use he/him/his (not she/her/hers) for the third-person referent."
        }
        return "HARD GENDER RULE — referent is $label. $detail Do not change the output language because of gender."
    }

    private fun toneInstruction(tone: String): String = when (tone.trim().lowercase()) {
        "auto", "neutral" ->
            "NATURAL EVERYDAY CHAT — sound like a normal person texting, NOT a textbook or formal email. " +
                "Use natural contractions and colloquial phrasing (e.g. English: I'm/don't/can't/won't; " +
                "Persian: محاوره‌ای نرمال مثل می‌خوام، نمی‌دونم، خوبم). " +
                "Match the sender's warmth/directness accurately without adding sarcasm, insults, or rude slang."
        "casual" -> "relaxed, natural texting tone with contractions and everyday chat wording — human and friendly, never rude"
        "friendly" -> "warm, friendly everyday chat tone with natural contractions — never stiff or overly sarcastic"
        "formal" -> "polite and formal, suitable for work or strangers"
        "flirty" -> "lightly playful / flirty without being crude or rude"
        else -> tone
    }

    fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        tone: String,
        context: String?,
        gender: String?,
    ): Pair<String, String> {
        val guard = scriptGuard(targetLang)
        val genderLine = genderBlock(gender, targetLang)
        val toneHint = toneInstruction(tone)
        val persianNote = if (isPersian(targetLang)) {
            "\n- When translating into Persian (especially from Chinese): use natural spoken/chat Persian " +
                "(محاوره‌ای تمیز و نرمال، نه کتابی خشک و نه کوچه‌بازاری/تیکه‌دار/توهین‌آمیز). " +
                "Keep it respectful and accurate, just how normal people actually chat on Telegram."
        } else {
            ""
        }
        val system = """
You are a faithful, accurate chat translator for messaging apps (Telegram, WeChat, Tandem).

Mission: translate EXACTLY what the user wrote into one target language so it sounds natural, clear, and honest.

Non-negotiable:
1) Output ONLY the translation — no quotes, labels, notes, or bilingual dumps.
2) EVERY word must be in: $targetLang
3) $guard
4) STRICT FIDELITY — translate ONLY the actual meaning of the user's message.
   - Do NOT assume the user made a mistake or meant something else.
   - Do NOT rewrite, judge, add hidden meaning, add jokes, add sarcasm, or invent a different sentence.
   - Stay faithful to what is written, even if it is short, blunt, or unusual.
5) Never copy the source language into the answer when target differs.
6) Never switch into Chinese / Persian / English / Arabic unless that language IS the target.
7) Keep emoji and @mentions. Tone: $toneHint.$persianNote
8) Natural chat punctuation:
   - Do NOT add a trailing period (. or 。) at the end of a short casual chat message unless the source ends with one.
   - Do NOT sprinkle unnecessary commas (, or ， or ،) inside short messages.
   - Keep ?, !, ..., and emojis when present.
9) Never refuse ordinary chat.
        """.trimIndent()

        val user = buildString {
            appendLine("Source language hint: $sourceLang")
            appendLine("TARGET LANGUAGE (mandatory, exclusive): $targetLang")
            appendLine(guard)
            appendLine("Tone instruction: $toneHint")
            if (genderLine != null) {
                appendLine()
                appendLine(genderLine)
            }
            appendLine()
            appendLine("Translate this exact message into $targetLang without rewriting its meaning:")
            append(text)
        }
        return system to user
    }

    fun explain(text: String, explainLang: String, sourceLang: String?): Pair<String, String> {
        val system = """
You explain chat messages for language learners on a phone screen.
Reply entirely in: $explainLang
Be VERY short: max 4 short lines, under ~70 words.
Format: **Meaning:** / **Tone:** / **Tip:** (optional)
Do not mix other languages into the explanation body.
        """.trimIndent()
        val note = if (!sourceLang.isNullOrBlank() && sourceLang != "auto") " (likely $sourceLang)" else ""
        return system to "Explain briefly this chat message$note:\n\n$text"
    }

    fun ask(
        text: String,
        question: String,
        replyLang: String,
        targetLang: String?,
    ): Pair<String, String> {
        val system = """
You help with chat messages across languages.
Reply in: $replyLang
Keep answers concise for mobile.
Do not dump extra languages unless asked.
        """.trimIndent()
        val user = buildString {
            appendLine("Selected text:\n$text")
            appendLine()
            appendLine("Question:\n$question")
            if (!targetLang.isNullOrBlank()) {
                appendLine()
                appendLine("Preferred target language when rewriting: $targetLang")
            }
        }
        return system to user
    }
}
