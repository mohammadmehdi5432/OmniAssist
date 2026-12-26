from __future__ import annotations

import asyncio
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi.testclient import TestClient
from google.genai import errors as genai_errors

from app import gemini
from app.main import app


class _FakeModels:
    def __init__(self, outcomes: dict[str, object]) -> None:
        self.outcomes = outcomes
        self.calls: list[str] = []

    async def generate_content(self, *, model: str, contents: str, config: object) -> object:
        self.calls.append(model)
        outcome = self.outcomes[model]
        if isinstance(outcome, BaseException):
            raise outcome
        if callable(outcome):
            return await outcome()
        return outcome


def _make_client(outcomes: dict[str, object]) -> tuple[object, _FakeModels]:
    fake_models = _FakeModels(outcomes)
    fake_client = SimpleNamespace(aio=SimpleNamespace(models=fake_models))
    return fake_client, fake_models


class FallbackTests(unittest.IsolatedAsyncioTestCase):
    def setUp(self) -> None:
        gemini.clear_caches()

    async def test_primary_3_5_is_always_tried_first(self) -> None:
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": SimpleNamespace(text="سلام"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            result = await gemini.generate(api_key="k", system="sys", user="hi")

        self.assertEqual(result, "سلام")
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite"])

    async def test_fallback_on_503_unavailable(self) -> None:
        err_503 = genai_errors.ServerError(
            503,
            {"error": {"code": 503, "message": "high demand", "status": "UNAVAILABLE"}},
        )
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_503,
                "gemini-3.1-flash-lite": SimpleNamespace(text="ترجمه شده"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            result = await gemini.generate(api_key="k", system="sys", user="hello")

        self.assertEqual(result, "ترجمه شده")
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"])

    async def test_429_cools_down_primary_for_next_request(self) -> None:
        err_429 = genai_errors.ClientError(429, {"error": {"code": 429, "status": "RESOURCE_EXHAUSTED"}})
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_429,
                "gemini-3.1-flash-lite": SimpleNamespace(text="fast ok"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            r1 = await gemini.generate(api_key="k", system="sys", user="hello")
            r2 = await gemini.generate(api_key="k", system="sys", user="hello again")

        self.assertEqual(r1, "fast ok")
        self.assertEqual(r2, "fast ok")
        # Second call skips cooled-down primary model immediately.
        self.assertEqual(
            fake_models.calls,
            ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.1-flash-lite"],
        )

    async def test_invalid_key_does_not_fallback(self) -> None:
        err_400_key = genai_errors.ClientError(
            400,
            {"error": {"code": 400, "message": "API key not valid", "status": "INVALID_ARGUMENT"}},
        )
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_400_key,
                "gemini-3.1-flash-lite": SimpleNamespace(text="should not run"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            with self.assertRaises(gemini.GeminiError) as ctx:
                await gemini.generate(api_key="bad", system="sys", user="hello")

        self.assertEqual(ctx.exception.status_code, 401)
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite"])

    async def test_safety_block_does_not_fallback(self) -> None:
        err_blocked = RuntimeError("Response blocked due to safety policy")
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_blocked,
                "gemini-3.1-flash-lite": SimpleNamespace(text="should not run"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            with self.assertRaises(gemini.GeminiError) as ctx:
                await gemini.generate(api_key="k", system="sys", user="hello")

        self.assertEqual(ctx.exception.status_code, 502)
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite"])

    async def test_empty_response_falls_back(self) -> None:
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": SimpleNamespace(text="   "),
                "gemini-3.1-flash-lite": SimpleNamespace(text="ok"),
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            result = await gemini.generate(api_key="k", system="sys", user="hello")

        self.assertEqual(result, "ok")
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"])

    async def test_timeout_falls_back(self) -> None:
        async def _hang() -> object:
            await asyncio.sleep(1.0)
            return SimpleNamespace(text="late")

        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": _hang,
                "gemini-3.1-flash-lite": SimpleNamespace(text="fast fallback"),
            }
        )
        with (
            patch.object(gemini, "_client", return_value=fake_client),
            patch.object(gemini.settings, "gemini_timeout_seconds", 0.05),
        ):
            result = await gemini.generate(api_key="k", system="sys", user="hello")

        self.assertEqual(result, "fast fallback")
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"])

    async def test_all_429_surfaces_quota_error(self) -> None:
        err_429 = genai_errors.ClientError(429, {"error": {"code": 429, "status": "RESOURCE_EXHAUSTED"}})
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_429,
                "gemini-3.1-flash-lite": err_429,
            }
        )
        with patch.object(gemini, "_client", return_value=fake_client):
            with self.assertRaises(gemini.GeminiError) as ctx:
                await gemini.generate(api_key="k", system="sys", user="hello")

        self.assertEqual(ctx.exception.status_code, 429)
        self.assertEqual(
            fake_models.calls,
            ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"],
        )

    def test_model_chain_deduplicates(self) -> None:
        self.assertEqual(
            gemini._build_model_chain("gemini-3.1-flash-lite"),
            ["gemini-3.1-flash-lite"],
        )


class EndpointTests(unittest.TestCase):
    def setUp(self) -> None:
        gemini.clear_caches()

    def test_health_keeps_3_5_as_default(self) -> None:
        client = TestClient(app)
        resp = client.get("/health")
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertEqual(data["status"], "ok")
        self.assertEqual(data["model"], "gemini-3.5-flash-lite")
        self.assertEqual(data["fallback_models"], ["gemini-3.1-flash-lite"])

    def test_assist_succeeds_via_fallback_on_503(self) -> None:
        err_503 = genai_errors.ServerError(
            503,
            {"error": {"code": 503, "message": "high demand", "status": "UNAVAILABLE"}},
        )
        fake_client, fake_models = _make_client(
            {
                "gemini-3.5-flash-lite": err_503,
                "gemini-3.1-flash-lite": SimpleNamespace(text="سلام دنیا"),
            }
        )
        client = TestClient(app)
        with patch.object(gemini, "_client", return_value=fake_client):
            resp = client.post(
                "/v1/assist",
                headers={"X-Gemini-API-Key": "test-key"},
                json={"action": "translate", "text": "Hello world", "target_lang": "Persian"},
            )

        self.assertEqual(resp.status_code, 200)
        self.assertEqual(resp.json(), {"action": "translate", "result": "سلام دنیا"})
        self.assertEqual(fake_models.calls, ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"])
