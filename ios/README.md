# OmniAssist on iOS

Apple does not allow `ACTION_PROCESS_TEXT`-style replace inside other apps.
Until a native Share Extension ships, use **Apple Shortcuts** with the same proxy API.

## One-time setup

1. Install [Shortcuts](https://apps.apple.com/app/shortcuts/id915249334) (built-in on modern iOS).
2. Create a new Shortcut named **OmniAssist**.
3. Add actions in order:

### Actions

1. **Ask for Input**  
   - Prompt: `Text to assist`  
   - Input Type: Text  
   - (Or use **Get Clipboard** instead, for Back Tap flows.)

2. **Choose from Menu**  
   - Translate & Polish  
   - Explain  
   - Ask AI  

3. Under **Ask AI** branch: **Ask for Input** → Prompt: `Your question`

4. **Get Contents of URL**
   - URL: `http://YOUR_SERVER:8787/v1/assist` (or your HTTPS domain)
   - Method: POST
   - Headers:
     - `Content-Type` = `application/json`
     - `X-Gemini-API-Key` = your Gemini key (store in a Shortcut variable / Ask Each Time)
   - Request Body → JSON:
     ```json
     {
       "action": "translate",
       "text": "Selected text variable",
       "source_lang": "Persian",
       "target_lang": "English",
       "explain_lang": "Persian",
       "tone": "casual",
       "question": "optional"
     }
     ```
     Map `action` from the menu (`translate` / `explain` / `ask`).

5. **Get Dictionary Value** → key `result`

6. **Show Result** (and optionally **Copy to Clipboard**)

## Fast trigger

Settings → Accessibility → Touch → **Back Tap** → Double Tap → OmniAssist.

Or: select text → Share → Shortcuts → OmniAssist (once you wrap the shortcut as a Share Sheet receiver).

## Native app (later)

SwiftUI app + Share Extension will reuse the same `/v1/assist` contract. No backend change needed.
