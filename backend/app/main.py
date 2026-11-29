from __future__ import annotations

import logging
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
async def health() -> dict[str, str]:
    return {"status": "ok", "model": settings.gemini_model}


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
        )
    elif body.action == "explain":
        system, user = build_explain_prompt(
            text=body.text,
            explain_lang=body.explain_lang,
            source_lang=None if body.source_lang == "auto" else body.source_lang,
        )
    else:
        if not (body.question and body.question.strip()):
            raise HTTPException(status_code=422, detail="question is required for ask")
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
    except GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc)) from exc

    return AssistResponse(action=body.action, result=result)
