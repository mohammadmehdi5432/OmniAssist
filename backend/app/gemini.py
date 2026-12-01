from __future__ import annotations

import logging

from google import genai
from google.genai import types

from app.config import settings

logger = logging.getLogger(__name__)


class GeminiError(Exception):
    def __init__(self, message: str, *, status_code: int = 502) -> None:
        super().__init__(message)
        self.status_code = status_code


def _client(api_key: str) -> genai.Client:
    return genai.Client(api_key=api_key)


async def generate(
    *,
    api_key: str,
    system: str,
    user: str,
    model: str | None = None,
) -> str:
    key = (api_key or "").strip()
    if not key:
        raise GeminiError("Missing Gemini API key", status_code=401)

    model_name = model or settings.gemini_model
    client = _client(key)

    try:
        response = await client.aio.models.generate_content(
            model=model_name,
            contents=user,
            config=types.GenerateContentConfig(
                system_instruction=system,
                # Lower temp follows language instructions more reliably (esp. CJK → Persian).
                temperature=0.1,
            ),
        )
    except Exception as exc:  # noqa: BLE001 — surface provider errors cleanly
        msg = str(exc)
        lower = msg.lower()
        status = 502
        if "api key" in lower or "permission" in lower or "401" in lower or "403" in lower:
            status = 401
        elif "quota" in lower or "rate" in lower or "429" in lower:
            status = 429
        logger.warning("Gemini call failed (%s): %s", status, msg)
        raise GeminiError(msg or "Gemini request failed", status_code=status) from exc

    text = (getattr(response, "text", None) or "").strip()
    if not text:
        raise GeminiError("Empty response from Gemini", status_code=502)
    return text
