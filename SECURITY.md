# Security notes (OmniAssist)

## Transport (fixed in v0.5.4+)

- Public API: **`https://omnilingo.torobpulse.ir`**
- TLS terminated at Cloudflare → origin nginx → local proxy
- Port `8787` is bound to **localhost only** (not exposed on the public IP)
- Older docs/APKs that used `http://141.11.45.43:8787` are **obsolete** — rotate any Gemini key that was used over plain HTTP

## What the proxy sees (honest model)

OmniAssist is a **user-key proxy**:

1. The Gemini API key is stored on the device / Shortcut.
2. Each request sends `X-Gemini-API-Key` to **your** proxy over HTTPS.
3. The proxy forwards the request to Gemini.

So:

| Claim | Reality |
|---|---|
| Key never leaves the phone to Google directly | Correct — phone → your proxy → Gemini |
| Key never leaves the phone at all | **False** — the proxy must see the key to call Gemini |
| Texts stay only on device | **False for active requests** — selected text is sent to the proxy (then Gemini) to translate/explain |

This is the same pattern as many open-source “bring your own key” apps. If you do not trust the proxy operator, do not use it — or self-host `backend/` on your own VPS.

## What we do **not** do (in this codebase)

- No analytics SDKs
- No ads
- No account system
- No background exfiltration beyond the assist request you trigger
- Android Accessibility is optional and used only to read/replace the focused chat field when you tap actions

## Recommendations for users

1. Use APK **v0.5.4+** (HTTPS).
2. Prefer a **restricted** Gemini key / rotate keys periodically.
3. If you previously used the HTTP IP build: **revoke that key** in Google AI Studio and create a new one.
4. Review source: [`android/`](android/), [`backend/`](backend/), [`ios-shortcut/`](ios-shortcut/).
5. Self-host if you want zero third-party proxy.

## iOS Shortcut

Same HTTPS endpoint. Do not embed a personal key in a public iCloud link — use Ask Each Time / local Config.
