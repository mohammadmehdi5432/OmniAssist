from __future__ import annotations

import logging
import re
from typing import Literal

from fastapi import FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from app.config import settings
from app.gemini import GeminiError, generate
from app.prompts import build_ask_prompt, build_explain_prompt, build_translate_prompt

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("omnassist")

app = FastAPI(
    title="OmniAssist Proxy",
    description="User-key Gemini proxy for chat translate / explain / ask.",
    version="0.1.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origin_list,
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)


class AssistRequest(BaseModel):
    action: Literal["translate", "explain", "ask"]
    text: str = Field(..., min_length=1, max_length=8000)
    source_lang: str = Field(default="auto", max_length=64)
    target_lang: str = Field(default="English", max_length=64)
    explain_lang: str = Field(default="Persian", max_length=64)
    tone: str = Field(default="casual", max_length=32)
    question: str | None = Field(default=None, max_length=2000)
    context: str | None = Field(default=None, max_length=4000)
    gender: str | None = Field(default=None, max_length=16)
    model: str | None = Field(default=None, max_length=128)


class AssistResponse(BaseModel):
    action: str
    result: str


def _extract_key(
    x_gemini_api_key: str | None,
    authorization: str | None,
) -> str:
    if x_gemini_api_key and x_gemini_api_key.strip():
        return x_gemini_api_key.strip()
    if authorization and authorization.lower().startswith("bearer "):
        return authorization[7:].strip()
    raise HTTPException(status_code=401, detail="Provide X-Gemini-API-Key header")


@app.get("/health")
async def health() -> dict[str, object]:
    return {
        "status": "ok",
        "model": settings.gemini_model,
        "fallback_models": settings.fallback_model_list,
    }


_CJK_RE = re.compile(r"[\u4e00-\u9fff]")
_PERSIAN_ARABIC_RE = re.compile(r"[\u0600-\u06ff]")

_EN_CONTRACTIONS: list[tuple[re.Pattern[str], str]] = [
    (re.compile(r"\b(I) am\b", re.IGNORECASE), r"\1'm"),
    (re.compile(r"\b(you|we|they) are\b", re.IGNORECASE), r"\1're"),
    (re.compile(r"\b(do) not\b", re.IGNORECASE), r"\1n't"),
    (re.compile(r"\b(does) not\b", re.IGNORECASE), r"\1n't"),
    (re.compile(r"\b(did) not\b", re.IGNORECASE), r"\1n't"),
    (re.compile(r"\b(can) ?not\b", re.IGNORECASE), r"\1't"),
    (re.compile(r"\b(will) not\b", re.IGNORECASE), "won't"),
    (re.compile(r"\b(would|should|could|is|are|was|were|have|has|had) not\b", re.IGNORECASE), r"\1n't"),
    (re.compile(r"\b(I|you|we|they) have\b", re.IGNORECASE), r"\1've"),
    (re.compile(r"\b(it|that|what|there|here|he|she) is\b", re.IGNORECASE), r"\1's"),
    (re.compile(r"\b(I|you|we|they) will\b", re.IGNORECASE), r"\1'll"),
]


def _apply_english_contractions(text: str) -> str:
    out = text
    for pattern, repl in _EN_CONTRACTIONS:
        def _sub(match: re.Match[str], r: str = repl) -> str:
            res = match.expand(r)
            first = match.group(0)[0]
            if first.isupper() and res[0].islower():
                return res[0].upper() + res[1:]
            return res
        out = pattern.sub(_sub, out)
    return out


def _strip_trailing_period(result: str, source_text: str) -> str:
    """Remove single robotic trailing periods unless the source intentionally ended with one."""
    out = result.strip()
    src = (source_text or "").strip()
    if not out:
        return out
    if src.endswith((".", "。")) and not src.endswith(".."):
        return out
    lines = out.split("\n")
    cleaned_lines: list[str] = []
    for line in lines:
        s = line.rstrip()
        if s.endswith(("...", "..", "…")):
            cleaned_lines.append(s)
        elif s.endswith(".") or s.endswith("。"):
            cleaned_lines.append(s[:-1].rstrip())
        else:
            cleaned_lines.append(line)
    return "\n".join(cleaned_lines).strip()


def _humanize_chat_output(result: str, *, source_text: str, target_lang: str, tone: str) -> str:
    """Apply lightweight, safe chat cleanup without changing meaning."""
    out = result.strip()
    if (tone or "").strip().lower() == "formal":
        return out
    if (target_lang or "").strip().lower().startswith("english"):
        out = _apply_english_contractions(out)
    out = _strip_trailing_period(out, source_text)
    return out


def _has_wrong_script(result: str, target_lang: str) -> bool:
    t = (target_lang or "").lower()
    if "persian" in t or "farsi" in t or "فارسی" in (target_lang or ""):
        # Reject Chinese characters leaking into Persian translations.
        return bool(_CJK_RE.search(result))
    if t.startswith("english"):
        return bool(_CJK_RE.search(result) or _PERSIAN_ARABIC_RE.search(result))
    if "chinese" in t or "中文" in (target_lang or ""):
        return bool(_PERSIAN_ARABIC_RE.search(result)) and not bool(_CJK_RE.search(result))
    return False


@app.post("/v1/assist", response_model=AssistResponse)
async def assist(
    body: AssistRequest,
    x_gemini_api_key: str | None = Header(default=None),
    authorization: str | None = Header(default=None),
) -> AssistResponse:
    api_key = _extract_key(x_gemini_api_key, authorization)

    if body.action == "translate":
        system, user = build_translate_prompt(
            text=body.text,
            source_lang=body.source_lang,
            target_lang=body.target_lang,
            tone=body.tone,
            context=body.context,
            gender=body.gender,
        )
    elif body.action == "explain":
        system, user = build_explain_prompt(
            text=body.text,
            explain_lang=body.explain_lang,
            source_lang=None if body.source_lang == "auto" else body.source_lang,
        )
    else:
        if not (body.question and body.question.strip()):
            raise HTTPException(status_code=422, detail="ERR_QUESTION_REQUIRED")
        system, user = build_ask_prompt(
            text=body.text,
            question=body.question.strip(),
            reply_lang=body.explain_lang,
            target_lang=body.target_lang,
        )

    try:
        result = await generate(
            api_key=api_key,
            system=system,
            user=user,
            model=body.model,
        )
        if body.action == "translate" and _has_wrong_script(result, body.target_lang):
            logger.warning(
                "Script leak detected for target_lang=%s; retrying with fallback model",
                body.target_lang,
            )
            fallback_model = settings.fallback_model_list[0] if settings.fallback_model_list else body.model
            strict_user = (
                user
                + f"\n\nCRITICAL: Your previous attempt left untranslated characters from the wrong language. "
                f"Output 100% ONLY in {body.target_lang}."
            )
            retry_result = await generate(
                api_key=api_key,
                system=system,
                user=strict_user,
                model=fallback_model,
            )
            if retry_result and not _has_wrong_script(retry_result, body.target_lang):
                result = retry_result
            elif retry_result:
                result = retry_result
        if body.action == "translate":
            result = _humanize_chat_output(
                result,
                source_text=body.text,
                target_lang=body.target_lang,
                tone=body.tone,
            )
    except GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=_friendly_detail(exc)) from exc

    return AssistResponse(action=body.action, result=result)


def _friendly_detail(exc: GeminiError) -> str:
    """Stable error codes for clients — never dump raw provider HTML/JSON."""
    msg = str(exc).lower()
    if exc.status_code == 401 or "api key" in msg or "permission" in msg or "invalid" in msg:
        return "ERR_INVALID_KEY"
    if exc.status_code == 429 or "quota" in msg or "rate" in msg or "exhausted" in msg:
        return "ERR_QUOTA"
    if "timeout" in msg or "timed out" in msg:
        return "ERR_TIMEOUT"
    if "blocked" in msg or "safety" in msg:
        return "ERR_BLOCKED"
    if exc.status_code >= 500:
        return "ERR_SERVER"
    return "ERR_PROVIDER"
