# Build the OmniAssist Shortcut on iPhone (10–15 min)

Open **Shortcuts** → **+** → name it **OmniAssist**.

Use these actions in order. Names match English iOS; Persian iOS labels are similar.

---

## 0) Settings Dictionary (edit once)

Add **Dictionary** named `Config` with keys:

| Key | Example value |
|---|---|
| `proxy_url` | `https://omnilingo.torobpulse.ir/v1/assist` |
| `gemini_api_key` | `AIza...` (your key) |
| `source_lang` | `auto` |
| `target_lang` | `English` |
| `explain_lang` | `Persian` |
| `tone` | `casual` |

Tip: keep the key in this Dictionary so you are not pasting it into every request by hand.

---

## 1) Get the text

**Option A — Back Tap / quick**

1. **Get Clipboard**

**Option B — Share Sheet** (later: enable “Show in Share Sheet” in Shortcut details)

1. **Receive** → Text / URLs from Share Sheet  
2. If empty → **Get Clipboard**

If clipboard is empty → **Show Notification** “Copy a message first” → **Stop**.

Store as variable `InputText`.

---

## 2) Choose action

**Choose from Menu**

- Translate
- Explain
- Reply EN (translate my draft → English)
- Ask

Set variable `Action` to:

| Menu | `Action` value |
|---|---|
| Translate | `translate` |
| Explain | `explain` |
| Reply EN | `translate` (+ force target English, source auto) |
| Ask | `ask` |

For **Ask**: **Ask for Input** → prompt `Your question` → variable `Question`.

For **Reply EN**: set `source_lang=auto`, `target_lang=English` for this run only.

---

## 3) Build JSON body

**Dictionary** → then **Get Dictionary from Input** is optional; easiest is **Text** as JSON with Magic Variables, or **Dictionary** + **Get Contents of URL** JSON body.

Recommended Dictionary fields:

- `action` ← `Action`
- `text` ← `InputText`
- `source_lang` ← Config.`source_lang` (or `auto` for Reply EN)
- `target_lang` ← Config.`target_lang` (or `English` for Reply EN)
- `explain_lang` ← Config.`explain_lang`
- `tone` ← Config.`tone`
- `question` ← `Question` (only for Ask; otherwise omit)

---

## 4) Call the proxy

**Get Contents of URL**

- URL ← Config.`proxy_url`
- Method ← **POST**
- Headers:
  - `Content-Type` = `application/json`
  - `X-Gemini-API-Key` = Config.`gemini_api_key`
- Request Body ← **JSON** ← the Dictionary from step 3

---

## 5) Show / copy result

1. **Get Dictionary Value** → key `result` (from the response)
2. If empty → show `detail` from error JSON if present
3. **Copy to Clipboard**
4. **Show Result** (or **Quick Look**)

Done.

---

## 6) Wire Back Tap

iPhone **Settings → Accessibility → Touch → Back Tap → Double Tap → OmniAssist**

Test: copy a Chinese/Persian message in WeChat → double-tap back → Translate → paste.

---

## 7) Share Sheet (optional)

Shortcut details (ⓘ) → enable **Show in Share Sheet** → accept **Text**.

Then: select text → Share → OmniAssist.

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| Network error | HTTP blocked on this Wi‑Fi — try cellular or put HTTPS in front of the proxy |
| 401 | Wrong / missing `X-Gemini-API-Key` |
| Chinese still comes out English | Set `target_lang` to `Persian` (or your real target) in Config |
| Empty clipboard | Copy the bubble first; some apps need long-press → Copy |
