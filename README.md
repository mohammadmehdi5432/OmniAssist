# OmniAssist

Open-source AI chat helper: select text in Telegram / WeChat / Tandem (or any app), then **Translate & Polish**, **Explain**, or **Ask AI**.

- Your **Gemini API key stays on the device**
- Requests go through a small **proxy** (Gemini geo/VPN limits hit the server, not the phone)
- Android: system text menu (`ACTION_PROCESS_TEXT`) — no floating bubble, no custom keyboard
- iOS: Apple Shortcuts (native Share Extension later) — see [`ios/README.md`](ios/README.md)

## Layout

```
backend/     FastAPI Gemini proxy
android/     Kotlin + Jetpack Compose
ios/         Shortcuts setup (no App Store required)
scripts/     smoke tests
```

## Proxy (this VPS)

Default public endpoint:

```text
http://141.11.45.43:8787
```

```bash
cd /var/www/OmniAssist
docker compose up -d --build
curl -s http://127.0.0.1:8787/health
./scripts/smoke_test.sh
# end-to-end:
# GEMINI_API_KEY=xxxx ./scripts/smoke_test.sh
```

### API

`POST /v1/assist`  
Header: `X-Gemini-API-Key: <user's Gemini key>`

```bash
curl -s http://127.0.0.1:8787/v1/assist \
  -H "Content-Type: application/json" \
  -H "X-Gemini-API-Key: YOUR_GEMINI_KEY" \
  -d '{
    "action": "translate",
    "text": "سلام خوبی؟ فردا میتونیم کال کنیم؟",
    "source_lang": "Persian",
    "target_lang": "English",
    "tone": "casual"
  }'
```

Actions: `translate` | `explain` | `ask` (`ask` needs `question`).

Optional env in `backend/.env`:

- `GEMINI_MODEL` (default `gemini-3.5-flash-lite`)
- `HTTPS_PROXY` / `HTTP_PROXY` / `ALL_PROXY` — leave unset to use compose WARP defaults; set empty to disable

## Android

1. Open `android/` in **Android Studio**
2. Sync Gradle → Run on a phone
3. Settings already default to `http://141.11.45.43:8787`
4. Paste your Gemini API key → Save
5. Select text in any app → **OmniAssist**

Or build APK via GitHub Actions (`.github/workflows/android.yml`) and download the artifact / Releases.

**Note:** some chat apps hide the system menu on received bubbles — double-tap to select, or work from the compose box / after Copy.

### Emulator

Set Proxy URL to `http://10.0.2.2:8787` (host loopback).

## iOS

See [`ios/README.md`](ios/README.md). Same proxy + same user API key. Back Tap or Share Sheet.

## Trust model

| Piece | Who holds it |
|---|---|
| Gemini API key | User device (sent only as header to *your* proxy) |
| Proxy | Your server — forwards to Gemini; no server-side Gemini key required |
| Prompts / model | Server-side — change without a new APK |

## License

MIT — see [LICENSE](LICENSE).
