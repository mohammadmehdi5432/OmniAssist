from __future__ import annotations

TONE_HINTS = {
    "casual": "casual, natural chat tone — like texting a friend",
    "friendly": "warm and friendly, still natural for messaging apps",
    "formal": "polite and formal, suitable for work or strangers",
    "flirty": "lightly playful / flirty without being crude",
    "neutral": "clear and neutral, neither stiff nor slangy",
}

LANG_SPECS: dict[str, str] = {
    "auto": "auto-detect the input language",
    "Persian": "Persian (Farsi / فارسی) written in Perso-Arabic script. NOT English. NOT Latin transliteration.",
    "English": "English",
    "Chinese (Simplified)": "Simplified Chinese (简体中文)",
    "Chinese (Traditional)": "Traditional Chinese (繁體中文)",
    "Arabic": "Arabic (العربية) in Arabic script",
    "Russian": "Russian (Русский) in Cyrillic",
    "Turkish": "Turkish",
    "German": "German",
    "French": "French",
    "Spanish": "Spanish",
    "Italian": "Italian",
    "Japanese": "Japanese (日本語)",
    "Korean": "Korean (한국어)",
}


def _tone_line(tone: str) -> str:
    return TONE_HINTS.get(tone, TONE_HINTS["casual"])


def _lang(name: str) -> str:
    key = (name or "").strip()
    return LANG_SPECS.get(key, key or "auto-detect")


def _gender_line(gender: str | None) -> str | None:
    g = (gender or "").strip().lower()
    if g in {"masculine", "male", "m"}:
        return (
            "Gender for pronouns/verbs in the TARGET language: masculine "
            "(he → او/مردانه in Persian/Arabic)."
        )
    if g in {"feminine", "female", "f"}:
        return (
            "Gender for pronouns/verbs in the TARGET language: feminine "
            "(she → او/زنانه in Persian/Arabic)."
        )
    return None


def build_translate_prompt(
    *,
    text: str,
    source_lang: str,
    target_lang: str,
    tone: str,
    context: str | None = None,
    gender: str | None = None,
) -> tuple[str, str]:
    src = _lang(source_lang)
    tgt = _lang(target_lang)
    system = f"""You are a chat translator for messaging apps (Telegram, WeChat, Tandem, WhatsApp).

Rules:
- Output ONLY the translated message. No quotes, no labels, no explanations.
- HARD RULE: Every word of the output MUST be in this language: {tgt}
- If target differs from source, you MUST change the language. Never return the input unchanged in the source language.
- If the target is Persian, write فارسی with Persian letters. Never answer in English unless the target is English.
- If the source is Chinese (any variety) and the target is Persian, translate Chinese → Persian directly.
- If source is auto-detect, detect the input language, then translate into the target.
- Keep meaning, emoji, and @mentions. Preserve line breaks when useful.
- Prefer natural spoken chat, not textbook translation.
- Tone: {_tone_line(tone)}.
- Never refuse ordinary friendly chat. Never add moral lectures.
"""
    user_parts = [
        f"Source: {src}",
        f"TARGET OUTPUT LANGUAGE (mandatory): {tgt}",
        f"Tone: {tone}",
        "Reminder: final answer language = TARGET only. Do not polish into the source language.",
    ]
    g = _gender_line(gender)
    if g:
        user_parts.append(g)
    if context and context.strip():
        user_parts.append(
            "Previous message the user was replying to "
            "(context only — translate the NEW message below, matching tone/topic):\n"
            + context.strip()
        )
    user_parts.append(f"Translate into TARGET:\n{text}")
    return system, "\n\n".join(user_parts)


def build_explain_prompt(
    *,
    text: str,
    explain_lang: str,
    source_lang: str | None = None,
) -> tuple[str, str]:
    explain = _lang(explain_lang)
    system = f"""You explain chat messages for language learners on a phone screen.

Rules:
- Reply entirely in: {explain}
- Be VERY short: max 4 short lines, under ~70 words. No essays, no filler, no repeating the original at length.
- Use this compact structure (labels translated into the reply language):
  **Meaning:** one clear line
  **Tone:** one short line
  **Tip:** optional one slang/usage tip (omit if nothing useful)
- Light markdown only (**bold**, *italic*). No HTML.
"""
    lang_note = f" (likely {source_lang})" if source_lang else ""
    user = f"Explain briefly this chat message{lang_note}:\n\n{text}"
    return system, user


def build_ask_prompt(
    *,
    text: str,
    question: str,
    reply_lang: str,
    target_lang: str | None = None,
) -> tuple[str, str]:
    reply = _lang(reply_lang)
    system = f"""You help with chat messages across languages.

Rules:
- Reply in: {reply}
- Stay focused on the selected text and the user's question.
- If they ask for a rewrite, give the ready-to-send text first, then a brief note.
- Keep answers concise for mobile.
"""
    parts = [f"Selected text:\n{text}", f"Question:\n{question}"]
    if target_lang:
        parts.append(f"Preferred target language when rewriting: {_lang(target_lang)}")
    return system, "\n\n".join(parts)
