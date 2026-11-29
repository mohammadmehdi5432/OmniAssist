# OmniAssist for iPhone (Apple Shortcuts)

No App Store. No sideload IPA. No red security screens.

On iOS you **cannot** draw an edge overlay over WeChat/Tandem. The practical path is an **Apple Shortcut** that talks to the same OmniAssist proxy the Android app uses.

```text
Copy message → Back Tap (or Share) → OmniAssist Shortcut → result + Copy
```

## Status

| Piece | Ready? |
|---|---|
| Proxy API contract | ✅ documented in [`API.md`](API.md) |
| Step-by-step Shortcut build | ✅ [`BUILD.md`](BUILD.md) |
| Request body templates | ✅ [`templates/`](templates/) |
| Public iCloud install link | ⏳ needs one iPhone user to export (see below) |

When someone publishes the iCloud link, drop it here:

```text
ICLOUD_SHORTCUT_URL=
```

Then every iPhone user installs with one tap.

---

## What you need

1. iPhone with **Shortcuts** (built-in)
2. Your own **Gemini API key** ([Google AI Studio](https://aistudio.google.com/apikey))
3. OmniAssist proxy (default):

```text
http://141.11.45.43:8787
```

> Prefer HTTPS later (Cloudflare / Caddy). HTTP works on many networks; some carriers/Wi‑Fi block cleartext — then use your own HTTPS frontend to the same proxy.

---

## Fast path for users (after iCloud link exists)

1. Open the iCloud Shortcut link → **Add Shortcut**
2. Edit Shortcut → set Dictionary keys:
   - `gemini_api_key` = your key
   - `target_lang` = e.g. `English` or `Persian`
   - `explain_lang` = e.g. `Persian`
   - `tone` = `casual` / `friendly` / `formal` / `flirty` / `neutral`
3. iOS Settings → Accessibility → Touch → **Back Tap** → Double Tap → **OmniAssist**
4. In WeChat / Tandem: **Copy** a message → double-tap the back of the phone → pick Translate / Explain → **Copy** the result → paste in chat

---

## Fast path for a contributor with an iPhone (10–15 min)

Follow [`BUILD.md`](BUILD.md), then:

1. In Shortcuts: ⋯ → **Share** → **Copy iCloud Link**
2. Open a GitHub issue or PR with the link
3. We paste it into this README under `ICLOUD_SHORTCUT_URL`

Checklist for exporters: [`EXPORT_CHECKLIST.md`](EXPORT_CHECKLIST.md)

---

## Why not a native Swift app yet?

- App Store / TestFlight needs Apple Developer ($99/year) + Mac + review
- Sideloaded `.ipa` from GitHub expires in 7 days (AltStore) — bad for normal users
- Shortcuts give **the same API quality** (translate / explain / tone) with zero install friction

Native Share Extension + keyboard can come later; **no backend change** required.

---

## Privacy (same as Android)

- Gemini key stays on the device (sent only as `X-Gemini-API-Key` to *your* proxy)
- Proxy forwards to Gemini; no server-side Gemini key required
- No account, no analytics in the Shortcut recipe
