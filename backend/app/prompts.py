from __future__ import annotations

TONE_HINTS = {
    "auto": (
        "SMART TONE MIRROR — carefully read the sender's exact vibe and reproduce it in the target language. "
        "If playful/teasing/cheeky, make it playful/teasing. If dry/cold/blunt/short, keep it dry/cold/blunt. "
        "If warm/affectionate, keep it warm. If annoyed or sarcastic, keep that edge. If formal, keep it formal. "
        "Never flatten the sender's personality into polite robotic phrasing."
    ),
    "neutral": (
        "SMART TONE MIRROR — carefully read the sender's exact vibe and reproduce it in the target language. "
        "If playful/teasing/cheeky, make it playful/teasing. If dry/cold/blunt/short, keep it dry/cold/blunt. "
        "If warm/affectionate, keep it warm. If annoyed or sarcastic, keep that edge. If formal, keep it formal. "
        "Never flatten the sender's personality into polite robotic phrasing."
    ),
    "casual": "casual, natural chat tone — like texting a friend quickly, not writing an email",
    "friendly": "warm and friendly, still natural for messaging apps",
    "formal": "polite and formal, suitable for work or strangers",
    "flirty": "lightly playful / flirty without being crude",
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
    return TONE_HINTS.get((tone or "").strip().lower(), TONE_HINTS["neutral"])


def _lang(name: str) -> str:
    key = (name or "").strip()
    return LANG_SPECS.get(key, key or "auto-detect")


def _is_chinese_target(target_lang: str) -> bool:
    return "chinese" in (target_lang or "").lower() or "中文" in (target_lang or "")


def _is_persian_target(target_lang: str) -> bool:
    t = (target_lang or "").lower()
    return "persian" in t or "farsi" in t or "فارسی" in (target_lang or "")


def _is_arabic_target(target_lang: str) -> bool:
    return "arabic" in (target_lang or "").lower() or "العرب" in (target_lang or "")


def _script_guard(target_lang: str) -> str:
    """Tell the model which scripts are forbidden for this target."""
    if _is_persian_target(target_lang):
        return (
            "Script lock: Perso-Arabic فارسی only. "
            "Forbidden in the output: Chinese characters, Latin English sentences, Cyrillic."
        )
    if _is_chinese_target(target_lang):
        return (
            "Script lock: Chinese characters only for the message body. "
            "Forbidden: Persian/Arabic script paragraphs, full English sentences (loan words/names OK)."
        )
    if (target_lang or "").lower().startswith("english") or target_lang == "English":
        return (
            "Script lock: English (Latin) only. "
            "Forbidden: Chinese characters, Persian/Arabic script (except rare names)."
        )
    if _is_arabic_target(target_lang):
        return (
            "Script lock: Arabic script only. "
            "Forbidden: Chinese characters, Persian-specific phrasing unless identical, English sentences."
        )
    return (
        f"Script lock: write only in {_lang(target_lang)}. "
        "Do not mix in a different language's script or sentences."
    )


def _gender_line(gender: str | None, target_lang: str) -> str | None:
    g = (gender or "").strip().lower()
    if g not in {"masculine", "male", "m", "feminine", "female", "f"}:
        return None

    feminine = g in {"feminine", "female", "f"}
    label = "FEMININE (she/her)" if feminine else "MASCULINE (he/him)"
    lines = [f"HARD GENDER RULE — the human referent is {label}."]

    if _is_chinese_target(target_lang):
        lines.append(
            "- Use 她 / 她们." if feminine else "- Use 他 / 他们."
        )
        lines.append("- Never swap 他/她 for this person.")
    elif _is_arabic_target(target_lang):
        lines.append(
            "- Use feminine pronouns/verb/adjective agreement (هي، ذهبت، …)."
            if feminine
            else "- Use masculine pronouns/verb/adjective agreement (هو، ذهب، …)."
        )
    elif _is_persian_target(target_lang):
        lines.append(
            "- Treat as female (دختر / خانم where natural); avoid پسر / آقا for this person."
            if feminine
            else "- Treat as male (پسر / آقا where natural); avoid دختر / خانم for this person."
        )
    else:
        lines.append(
            "- Keep she/her/hers consistently."
            if feminine
            else "- Keep he/him/his consistently."
        )

    lines.append("- Do not change the output language because of gender.")
    return "\n".join(lines)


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
    guard = _script_guard(target_lang)
    gender_rule = _gender_line(gender, target_lang)

    system = f"""You are a native-sounding chat translator for messaging apps (Telegram, WeChat, Tandem).

Mission: translate ONE user message into exactly one target language so it sounds like a real human texted it, NOT a translator tool.

Non-negotiable:
1) Output ONLY the translation — no quotes, labels, notes, or bilingual dumps.
2) EVERY word must be in: {tgt}
3) {guard}
4) Never copy the source language into the answer when target differs.
5) Never switch into Chinese / Persian / English / Arabic unless that language IS the target.
6) Context (if any) is background meaning only — never translate it, never match its language.
7) Keep emoji and @mentions. Tone: {_tone_line(tone)}.
8) Natural texting punctuation (anti-translator style):
   - Do NOT put a trailing period (. or 。) at the end of a casual/short chat message unless the source text itself intentionally ends with one to sound cold, deadpan, or formal.
   - Do NOT sprinkle unnecessary commas (, or ， or ،) inside short messages. Write naturally the way native speakers actually text (short flowing clauses, space, or a natural connector instead of textbook commas).
   - Keep ?, !, ..., and emojis when they match the vibe.
   - Avoid stiff literal translationese; pick the wording a real native speaker in that exact mood would actually send.
9) Never refuse ordinary friendly chat.
"""

    user_parts = [
        f"Source language hint: {src}",
        f"TARGET LANGUAGE (mandatory, exclusive): {tgt}",
        guard,
        f"Tone instruction: {_tone_line(tone)}",
    ]
    if gender_rule:
        user_parts.append(gender_rule)
    if context and context.strip():
        user_parts.append(
            "CONTEXT (do not translate; do not imitate its language; use only for topic/tone):\n"
            + context.strip()
        )
    user_parts.append(
        f"Translate this message into {tgt} only:\n{text}"
    )
    return system.strip(), "\n\n".join(user_parts)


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
- Do not mix other languages into the explanation body.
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
- If they ask for a rewrite, give the ready-to-send text first (with natural chat punctuation, no stiff trailing period or comma spam), then a brief note.
- Keep answers concise for mobile.
- Do not dump extra languages unless asked.
"""
    parts = [f"Selected text:\n{text}", f"Question:\n{question}"]
    if target_lang:
        parts.append(f"Preferred target language when rewriting: {_lang(target_lang)}")
    return system, "\n\n".join(parts)
