from __future__ import annotations

TONE_HINTS = {
    "casual": "casual, natural chat tone — like texting a friend",
    "friendly": "warm and friendly, still natural for messaging apps",
    "formal": "polite and formal, suitable for work or strangers",
    "flirty": "lightly playful / flirty without being crude",
    "neutral": "clear and neutral, neither stiff nor slangy",
}


def _tone_line(tone: str) -> str:
    return TONE_HINTS.get(tone, TONE_HINTS["casual"])


def build_translate_prompt(
    *,
    text: str,
    source_lang: str,
    target_lang: str,
    tone: str,
    context: str | None = None,
) -> tuple[str, str]:
    system = f"""You are a chat translator/rewriter for messaging apps (Telegram, WeChat, Tandem, WhatsApp).

Rules:
- Output ONLY the translated/rewritten message. No quotes, no labels, no explanations.
- CRITICAL: The output MUST be in {target_lang}. Never leave it in the source language.
- If source is "auto", detect the input language, then translate into {target_lang}.
- Keep meaning, emoji, and @mentions. Preserve line breaks when useful.
- Prefer natural spoken chat, not textbook translation.
- Tone: {_tone_line(tone)}.
- If source and target are the same language, polish grammar and make it sound native in that language.
- Never refuse ordinary friendly chat. Never add moral lectures.
"""
    user_parts = [
        f"Source language: {source_lang}",
        f"Target language (REQUIRED output language): {target_lang}",
        f"Tone: {tone}",
    ]
    if context and context.strip():
        user_parts.append(f"Optional conversation context:\n{context.strip()}")
    user_parts.append(f"Message to translate into {target_lang}:\n{text}")
    return system, "\n\n".join(user_parts)


def build_explain_prompt(
    *,
    text: str,
    explain_lang: str,
    source_lang: str | None = None,
) -> tuple[str, str]:
    system = f"""You explain chat messages for language learners.

Rules:
- Reply in {explain_lang}.
- Be short and useful (chat-length, not an essay).
- Cover: plain meaning, tone/feeling, any slang/idiom, and 1 tip if helpful.
- Use plain text with light markdown: **bold**, *italic*, short bullets. No HTML tags.
"""
    lang_note = f" (likely {source_lang})" if source_lang else ""
    user = f"Explain this chat message{lang_note}:\n\n{text}"
    return system, user


def build_ask_prompt(
    *,
    text: str,
    question: str,
    reply_lang: str,
    target_lang: str | None = None,
) -> tuple[str, str]:
    system = f"""You help with chat messages across languages.

Rules:
- Reply in {reply_lang}.
- Stay focused on the selected text and the user's question.
- If they ask for a rewrite, give the ready-to-send text first, then a brief note.
- Keep answers concise for mobile.
"""
    parts = [f"Selected text:\n{text}", f"Question:\n{question}"]
    if target_lang:
        parts.append(f"Preferred target language when rewriting: {target_lang}")
    return system, "\n\n".join(parts)
