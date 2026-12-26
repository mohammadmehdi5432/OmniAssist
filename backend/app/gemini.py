from __future__ import annotations

import asyncio
import hashlib
import logging
import time

from google import genai
from google.genai import types

from app.config import settings

logger = logging.getLogger(__name__)

# Reuse clients per API key so TLS/HTTP connections stay warm across requests.
_MAX_CACHED_CLIENTS = 64
_clients: dict[str, genai.Client] = {}

# Cooldown deadlines (monotonic seconds) keyed by (key_digest, model_name).
# Prevents paying 429/404 latency on every single request while a model is exhausted.
_cooldowns: dict[tuple[str, str], float] = {}


class GeminiError(Exception):
    def __init__(self, message: str, *, status_code: int = 502) -> None:
        super().__init__(message)
        self.status_code = status_code


def _key_digest(api_key: str) -> str:
    return hashlib.sha256(api_key.encode("utf-8")).hexdigest()[:16]


def _client(api_key: str) -> genai.Client:
    cached = _clients.get(api_key)
    if cached is not None:
        return cached
    if len(_clients) >= _MAX_CACHED_CLIENTS:
        _clients.pop(next(iter(_clients)))
    client = genai.Client(api_key=api_key)
    _clients[api_key] = client
    return client


def clear_caches() -> None:
    """Reset in-memory client and cooldown caches (useful for tests)."""
    _clients.clear()
    _cooldowns.clear()


def _build_model_chain(primary: str | None) -> list[str]:
    """Return ordered, deduplicated models starting with primary (default 3.5)."""
    first = (primary or "").strip() or settings.gemini_model
    chain: list[str] = [first]
    for candidate in settings.fallback_model_list:
        if candidate not in chain:
            chain.append(candidate)
    return chain


def _apply_cooldowns(key_id: str, models: list[str]) -> list[str]:
    """Move cooled-down models out of the active chain unless every model is cooled down."""
    now = time.monotonic()
    active: list[str] = []
    for model_name in models:
        until = _cooldowns.get((key_id, model_name))
        if until is None or now >= until:
            if until is not None:
                _cooldowns.pop((key_id, model_name), None)
            active.append(model_name)
    return active if active else models


def _record_cooldown(key_id: str, model_name: str, status: int, raw_msg: str) -> None:
    lower = raw_msg.lower()
    if status == 429:
        ttl = settings.gemini_cooldown_429_seconds
    elif "not_found" in lower or "404" in lower or "no longer available" in lower:
        ttl = settings.gemini_cooldown_404_seconds
    else:
        return
    if ttl > 0:
        _cooldowns[(key_id, model_name)] = time.monotonic() + ttl
        logger.info("Cooling down model=%s for %.0fs (status=%s)", model_name, ttl, status)


def _classify_error(exc: Exception) -> tuple[int, bool]:
    """Map an upstream exception to (http_status, should_try_fallback)."""
    if isinstance(exc, asyncio.TimeoutError):
        return 502, True

    msg = str(exc)
    lower = msg.lower()
    code = getattr(exc, "code", None)

    if "api key" in lower or "api_key_invalid" in lower or "permission" in lower or "unauthenticated" in lower:
        return 401, False
    if "blocked" in lower or "safety" in lower:
        return 502, False

    if isinstance(code, int):
        if code in (401, 403):
            return 401, False
        if code == 429:
            return 429, True
        if code == 404 or code >= 500:
            return 502, True
        return 502, False

    if "401" in lower or "403" in lower:
        return 401, False
    if "quota" in lower or "rate" in lower or "429" in lower or "resource_exhausted" in lower:
        return 429, True
    if "timeout" in lower or "timed out" in lower:
        return 502, True
    return 502, True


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

    key_id = _key_digest(key)
    models = _apply_cooldowns(key_id, _build_model_chain(model))
    client = _client(key)
    config = types.GenerateContentConfig(
        system_instruction=system,
        # Slightly warm temperature produces natural human chat instead of stiff textbook phrasing,
        # while still honoring the strict script-lock instructions.
        temperature=0.25,
    )

    last_status = 502
    last_msg = "Gemini request failed"

    for idx, model_name in enumerate(models):
        try:
            response = await asyncio.wait_for(
                client.aio.models.generate_content(
                    model=model_name,
                    contents=user,
                    config=config,
                ),
                timeout=settings.gemini_timeout_seconds,
            )
        except Exception as exc:  # noqa: BLE001 — surface provider errors cleanly
            status, should_fallback = _classify_error(exc)
            msg = (
                "Request timed out"
                if isinstance(exc, asyncio.TimeoutError)
                else (str(exc) or "Gemini request failed")
            )
            last_status, last_msg = status, msg
            logger.warning("Gemini call failed (model=%s, status=%s): %s", model_name, status, msg)
            _record_cooldown(key_id, model_name, status, msg)
            if not should_fallback or idx == len(models) - 1:
                raise GeminiError(msg, status_code=status) from exc
            continue

        text = (getattr(response, "text", None) or "").strip()
        if text:
            if idx > 0:
                logger.info("Gemini fallback succeeded with model=%s (primary=%s)", model_name, models[0])
            return text

        last_status, last_msg = 502, "Empty response from Gemini"
        logger.warning("Empty response from Gemini (model=%s)", model_name)
        if idx == len(models) - 1:
            raise GeminiError(last_msg, status_code=502)

    raise GeminiError(last_msg, status_code=last_status)
