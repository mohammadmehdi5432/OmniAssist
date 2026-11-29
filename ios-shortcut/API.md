# OmniAssist Proxy API (iOS Shortcut contract)

Same contract as the Android app. Base URL (default):

```text
https://omnilingo.torobpulse.ir
```

## Health

```http
GET /health
```

```json
{ "status": "ok", "model": "gemini-3.5-flash-lite" }
```

## Assist

```http
POST /v1/assist
Content-Type: application/json
X-Gemini-API-Key: <USER_GEMINI_KEY>
```

### Body

| Field | Type | Required | Notes |
|---|---|---|---|
| `action` | string | yes | `translate` \| `explain` \| `ask` |
| `text` | string | yes | selected / clipboard message (1–8000 chars) |
| `source_lang` | string | no | default `auto` |
| `target_lang` | string | no | default `English` — **output language for translate** |
| `explain_lang` | string | no | default `Persian` — language of explain / ask replies |
| `tone` | string | no | `casual` \| `friendly` \| `formal` \| `flirty` \| `neutral` |
| `question` | string | for `ask` | required when action is `ask` |
| `context` | string | no | optional conversation context |
| `model` | string | no | override server default model |

### Language values (use these exact strings)

`auto`, `Persian`, `English`, `Chinese (Simplified)`, `Chinese (Traditional)`, `Arabic`, `Russian`, `Turkish`, `German`, `French`, `Spanish`, `Italian`, `Japanese`, `Korean`

### Response

```json
{
  "action": "translate",
  "result": "Hey, how are you? Can we call tomorrow?"
}
```

Errors: HTTP 401 missing key · 422 validation · 429/502 Gemini/provider issues. Body often `{ "detail": "..." }`.

## Examples

### Translate → English

```bash
curl -s https://omnilingo.torobpulse.ir/v1/assist \
  -H "Content-Type: application/json" \
  -H "X-Gemini-API-Key: YOUR_KEY" \
  -d @templates/translate_en.json
```

### Explain in Persian

```bash
curl -s https://omnilingo.torobpulse.ir/v1/assist \
  -H "Content-Type: application/json" \
  -H "X-Gemini-API-Key: YOUR_KEY" \
  -d @templates/explain_fa.json
```

### Ask

```bash
curl -s https://omnilingo.torobpulse.ir/v1/assist \
  -H "Content-Type: application/json" \
  -H "X-Gemini-API-Key: YOUR_KEY" \
  -d @templates/ask.json
```

## Behaviour notes (match Android)

- **Translate** output must be entirely in `target_lang` (Persian → فارسی script, not English).
- **Explain** is short: Meaning / Tone / Tip (~70 words).
- **Ask** replies in `explain_lang`.
- Tone only affects naturalness of chat phrasing.
