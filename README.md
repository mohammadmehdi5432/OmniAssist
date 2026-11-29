# OmniAssist

Open-source AI chat helper: select text in Telegram / WeChat / Tandem (or any app), then **Translate & Polish**, **Explain**, or **Ask AI**.

- Bring your own **Gemini API key** (sent over **HTTPS** to the proxy as a request header)
- Requests go through a small **proxy** (Gemini geo/VPN limits hit the server, not the phone) — see [`SECURITY.md`](SECURITY.md)
- Android: edge overlay + text menu / share (APK on GitHub Releases)
- iOS: **Apple Shortcuts** (no App Store) — see [`ios-shortcut/`](ios-shortcut/)

## Layout

```
backend/        FastAPI Gemini proxy
android/        Kotlin + Jetpack Compose
ios-shortcut/   iPhone Shortcuts recipe + API contract (no App Store)
ios/            pointer to ios-shortcut/
scripts/        smoke tests
```

## Proxy

Public HTTPS endpoint:

```text
https://omnilingo.torobpulse.ir
```

```bash
cd /var/www/OmniAssist
docker compose up -d --build
curl -s https://omnilingo.torobpulse.ir/health
./scripts/smoke_test.sh https://omnilingo.torobpulse.ir
# end-to-end:
# GEMINI_API_KEY=xxxx ./scripts/smoke_test.sh https://omnilingo.torobpulse.ir
```

### API

`POST /v1/assist`  
Header: `X-Gemini-API-Key: <user's Gemini key>`

```bash
curl -s https://omnilingo.torobpulse.ir/v1/assist \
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

### Download APK (no Android Studio needed)

Latest: **[Releases](https://github.com/mohammadmehdi5432/OmniAssist/releases)** (`OmniAssist-*-debug.apk`)

1. Install the APK (allow unknown sources)
2. Open **OmniAssist** → paste one or more Gemini API keys (one per line) → Save
3. Select text in any app → **OmniAssist** (check ⋯ if the icon is hidden)
4. UI languages: English / فارسی / 简体中文 / 繁體中文

Proxy URL is built into the app (not shown in settings). Rate-limited keys failover to the next key automatically.

### Build from source

Open `android/` in Android Studio, or let GitHub Actions (`.github/workflows/android.yml`) produce the APK.

**Note:** some chat apps hide the system menu on received bubbles — double-tap to select, or work from the compose box / after Copy.

## iOS (no App Store)

iPhone cannot sideload like Android and cannot show an edge overlay over WeChat.

Use **Apple Shortcuts** with the same proxy:

→ **[`ios-shortcut/README.md`](ios-shortcut/README.md)**  
→ Build steps: [`ios-shortcut/BUILD.md`](ios-shortcut/BUILD.md)  
→ فارسی: [`ios-shortcut/README.fa.md`](ios-shortcut/README.fa.md)

Flow: **Copy → Back Tap → Translate/Explain → Copy → Paste**.

Public iCloud install link will be pasted into `ios-shortcut/README.md` once an iPhone contributor exports it ([`EXPORT_CHECKLIST.md`](ios-shortcut/EXPORT_CHECKLIST.md)).

## Trust model

| Piece | Who holds it |
|---|---|
| Gemini API key | Stored on device; sent over HTTPS as `X-Gemini-API-Key` to the proxy |
| Selected chat text | Sent to the proxy (then Gemini) only when you run Translate/Explain/Ask |
| Proxy | Your server — forwards to Gemini; no server-side Gemini key required |
| Prompts / model | Server-side — change without a new APK |

Full write-up: [`SECURITY.md`](SECURITY.md).

## License

MIT — see [LICENSE](LICENSE).
