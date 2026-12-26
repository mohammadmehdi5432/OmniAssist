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
            "SMART TONE MIRROR — carefully read the sender's exact vibe and reproduce it in the target language. " +
                "If playful/teasing/cheeky, make it playful/teasing. If dry/cold/blunt/short, keep it dry/cold/blunt. " +
                "If warm/affectionate, keep it warm. If annoyed or sarcastic, keep that edge. If formal, keep it formal. " +
                "Never flatten personality into polite robotic phrasing."
        "casual" -> "casual, natural chat tone — like texting a friend quickly, not writing an email"
        "friendly" -> "warm and friendly, still natural for messaging apps"
        "formal" -> "polite and formal, suitable for work or strangers"
        "flirty" -> "lightly playful / flirty without being crude"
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
        val system = """
You are a native-sounding chat translator for messaging apps (Telegram, WeChat, Tandem).

Mission: translate ONE user message into exactly one target language so it sounds like a real human texted it, NOT a translator tool.

Non-negotiable:
1) Output ONLY the translation — no quotes, labels, notes, or bilingual dumps.
2) EVERY word must be in: $targetLang
3) $guard
4) Never copy the source language into the answer when target differs.
5) Never switch into Chinese / Persian / English / Arabic unless that language IS the target.
6) Context (if any) is background meaning only — never translate it, never match its language.
7) Keep emoji and @mentions. Tone: $toneHint.
8) Natural texting punctuation (anti-translator style):
   - Do NOT put a trailing period (. or 。) at the end of a casual/short chat message unless the source text itself intentionally ends with one to sound cold, deadpan, or formal.
   - Do NOT sprinkle unnecessary commas (, or ， or ،) inside short messages. Write naturally the way native speakers actually text.
   - Keep ?, !, ..., and emojis when they match the vibe.
   - Avoid stiff literal translationese.
9) Never refuse ordinary friendly chat.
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
            if (!context.isNullOrBlank()) {
                appendLine()
                appendLine("CONTEXT (do not translate; do not imitate its language; use only for topic/tone):")
                appendLine(context.trim())
            }
            appendLine()
            appendLine("Translate this message into $targetLang only:")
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
