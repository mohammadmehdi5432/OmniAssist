# Export checklist (iPhone contributor)

Use this when you have built the Shortcut from [`BUILD.md`](BUILD.md) and want to publish an install link for everyone.

## Before exporting

- [ ] Shortcut name is **OmniAssist**
- [ ] `proxy_url` defaults to `https://omnilingo.torobpulse.ir/v1/assist`
- [ ] `gemini_api_key` is **empty** or marked Ask Each Time — **do not ship your personal key in the iCloud link**
- [ ] Menu has at least: Translate / Explain / Reply EN / Ask
- [ ] Result is copied to clipboard + shown on screen
- [ ] Tested on cellular with a real Gemini key
- [ ] Tested Chinese → Persian (`target_lang=Persian`) and Persian → English

## Export

1. Shortcuts → OmniAssist → share sheet → **Copy iCloud Link**
2. Paste into a GitHub issue titled `iOS Shortcut iCloud link` **or** open a PR editing `ios-shortcut/README.md`:

```markdown
ICLOUD_SHORTCUT_URL=https://www.icloud.com/shortcuts/........
```

3. Optional: screenshot of the action list for the README

## After merge

Maintainers paste the URL into the top of [`README.md`](README.md) and mention it on the next GitHub Release notes.
