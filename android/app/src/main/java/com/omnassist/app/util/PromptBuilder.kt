package com.omnassist.app.util

/** Mirrors backend prompts for direct-to-Gemini mode. */
object PromptBuilder {

    fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        tone: String,
        context: String?,
        gender: String?,
    ): Pair<String, String> {
        val genderLine = when (gender?.lowercase()) {
            "masculine", "male" ->
                "Gender for pronouns/verbs in the TARGET language: masculine (he/او مذکر)."
            "feminine", "female" ->
                "Gender for pronouns/verbs in the TARGET language: feminine (she/او مونث)."
            else -> null
        }
        val system = """
You are a chat translator for messaging apps (Telegram, WeChat, Tandem, WhatsApp).

Rules:
- Output ONLY the translated message. No quotes, no labels, no explanations.
- HARD RULE: Every word of the output MUST be in: $targetLang
- Never leave the text in the source language when target is different.
- If target is Persian, write فارسی script — not English.
- Keep meaning, emoji, and @mentions.
- Prefer natural spoken chat. Tone: $tone.
- Never refuse ordinary friendly chat.
        """.trimIndent()

        val user = buildString {
            appendLine("Source: $sourceLang")
            appendLine("TARGET OUTPUT LANGUAGE (mandatory): $targetLang")
            appendLine("Tone: $tone")
            if (genderLine != null) appendLine(genderLine)
            appendLine("Reminder: final answer language = TARGET only. Do not polish into the source language.")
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
