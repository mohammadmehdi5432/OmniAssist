package com.omnassist.app.util

/** Mirrors backend prompts for direct-to-Gemini mode. */
object PromptBuilder {

    private fun genderBlock(gender: String?): String? = when (gender?.lowercase()) {
        "masculine", "male", "m" ->
            """
            HARD GENDER RULE — the human referent is MASCULINE (he/him).
            - Chinese: use 他 / 他们 (never 她).
            - Arabic: masculine pronouns/verb/adjective agreement.
            - Persian: treat the person as male (پسر / آقا / مرد where natural); do not use دختر، خانم forms for this person.
            - Keep he/him/his consistently. Never switch this person to feminine.
            """.trimIndent()
        "feminine", "female", "f" ->
            """
            HARD GENDER RULE — the human referent is FEMININE (she/her).
            - Chinese: use 她 / 她们 (never 他 for this person).
            - Arabic: feminine pronouns/verb/adjective agreement.
            - Persian: treat the person as female (دختر / خانم / زن where natural); do not use پسر، آقا forms for this person.
            - Keep she/her/hers consistently. Never switch this person to masculine.
            """.trimIndent()
        else -> null
    }

    fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        tone: String,
        context: String?,
        gender: String?,
    ): Pair<String, String> {
        val genderLine = genderBlock(gender)
        val system = buildString {
            appendLine("You are a chat translator for messaging apps (Telegram, WeChat, Tandem, WhatsApp).")
            appendLine()
            appendLine("Rules:")
            appendLine("- Output ONLY the translated message. No quotes, no labels, no explanations.")
            appendLine("- HARD RULE: Every word of the output MUST be in: $targetLang")
            appendLine("- Never leave the text in the source language when target is different.")
            appendLine("- If target is Persian, write فارسی script — not English.")
            appendLine("- Keep meaning, emoji, and @mentions.")
            appendLine("- Prefer natural spoken chat. Tone: $tone.")
            appendLine("- Never refuse ordinary friendly chat.")
            if (genderLine != null) {
                appendLine("- Apply the HARD GENDER RULE from the user message exactly.")
            }
        }.trim()

        val user = buildString {
            appendLine("Source: $sourceLang")
            appendLine("TARGET OUTPUT LANGUAGE (mandatory): $targetLang")
            appendLine("Tone: $tone")
            appendLine("Reminder: final answer language = TARGET only. Do not polish into the source language.")
            if (genderLine != null) {
                appendLine()
                appendLine(genderLine)
            }
            if (!context.isNullOrBlank()) {
                appendLine()
                appendLine("Previous message the user was replying to (for context only — translate the NEW message below):")
                appendLine(context.trim())
            }
            appendLine()
            appendLine("Translate into TARGET:")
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
