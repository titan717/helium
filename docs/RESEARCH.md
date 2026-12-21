# Vaani research notes

This is the research behind Vaani: what the category leader does, what the open-source alternatives do, what we copied as ideas, and what we deliberately did differently. It was written in December 2026.

## How we studied each product

| Product | What we used | Licence and what we could reuse |
|---|---|---|
| Wispr Flow | Public docs, the marketing and pricing pages, Play Store reviews, press. We did not run the app: it needs an account, and its binaries are proprietary. | Proprietary. We used ideas and observed behaviour only. |
| OpenWhispr 1.12.7 | We downloaded the shipped Linux `.deb`, unpacked the Electron `app.asar` and analysed it with REA (evidence `ev_eb1b54d4bd0fb8a23ed31270511a62c69a927879f2f8d011efb9a66d4bb58228`, 17 focused files, binary-based). We also read the public source. | MIT. We still wrote all of Vaani's code from scratch in Kotlin. |
| Bulbul 1.2.3 | We downloaded the Linux `.deb` and the Android APK, read the README and site, and looked at how it behaves. | GPL-3.0. We did not copy or adapt any code. We only studied behaviour and features. |

The downloaded artifacts and their SHA-256 checksums are kept outside the repo. None of them is redistributed here.

## Why Wispr Flow succeeded

1. One gesture, everywhere. On desktop you hold one shortcut and speak, and the text lands in whatever app has focus. On Android the "Flow Bubble" does the same job ([Wispr docs](https://docs.wisprflow.ai/articles/2772472373)). Users never have to learn a separate editor.
2. Output you can send as-is. Fillers, false starts and "actually, make that 6" corrections are cleaned up by an LLM, so the text reads as written prose rather than a transcript.
3. Personal vocabulary. The dictionary, snippets and per-app styles turn a generic model into "my" model.
4. Habit loops. Words-per-minute, time saved and streaks give you a reason to come back. Reported usage is around 100 dictations per user per day, with about 20% paid conversion ([Okara](https://okara.ai/blog/how-wispr-flow-grew)).
5. Distribution and trust. It is on every platform, used at more than 10,000 enterprises, and raised $280M at a $2B valuation in August 2026 ([Reuters](https://www.reuters.com/5f374b32b07b/technology/wispr-flow-valued-2-billion-latest-funding-round-2026-08-17/)).
6. Marketing site and SEO. A single promise in a large serif headline ("Don't type, just speak."), a lavender CTA on cream, the platform list shown right under the CTA, then a live "before and after" animation ([wisprflow.ai](https://wisprflow.ai/)). Pricing is a free tier of 2,000 words a week, then Pro at $15/mo, or $12/mo billed yearly ([pricing](https://wisprflow.ai/pricing)).

![Wispr Flow homepage](research/wispr-home-desktop.jpg)

### Wispr Flow critique

- It costs money and is metered. The weekly word cap is the most common complaint in Play Store reviews ([Google Play](https://play.google.com/store/apps/details?id=com.wispr.flowapp&hl=en_IN)).
- It is heavy. Users report high resource use and slow starts ([Wikipedia](https://en.wikipedia.org/wiki/Wispr_Flow)).
- The Android bubble drifts or gets in the way, according to Play Store reviews.
- It is cloud-only and needs an account. Transcription needs internet, and the audio goes to Wispr's own servers.
- Command Mode (editing selected text by voice) is a Pro feature.

## OpenWhispr

![OpenWhispr homepage](research/openwhispr-home-desktop.jpg)

Compliments:
- An honest positioning hero: "Type 40 words a minute. Or speak 150." BYOK plus local models, more than 150k downloads, and FAQ JSON-LD that earns rich results ([openwhispr.com](https://openwhispr.com/)).
- Strong engineering details, confirmed in the shipped bundle:
  - `clipboard.js` saves and restores the clipboard, waits for modifier keys to be released, and detects terminals to pick the right paste chord.
  - `hotkeyManager` supports push-to-talk and tap modes with modifier-only chords.
  - `dictionaryEchoFilter` catches the case where Whisper parrots the prompt back as the transcript.
  - It also has `smartSpacing`, `stripThinking`, `noSpeechSegments` and `dictationCues`.

Critique:
- Electron. A download of more than 100 MB and high idle memory for an app that mostly sits in the tray.
- The settings surface is large, with many model and provider choices, and new users can get lost.
- The homepage leads with enterprise compliance badges and a cookie banner. Individual users have to work to find the actual product.

## Bulbul

![Bulbul homepage](research/bulbul-home-desktop.jpg)

Compliments:
- A focused, cheap stack: Groq BYOK with Whisper large-v3-turbo plus a Qwen cleanup model, so dictation is close to free and very fast ([GitHub](https://github.com/codedpool/bulbul)).
- Clear Raw, Clean and Polished modes, per-app tone, snippets, and an Android bubble driven by an accessibility service ([bulbultypes.xyz](https://bulbultypes.xyz/)).

Critique:
- The desktop app is Tauri, so its UI is a webview.
- Telemetry goes to Supabase and is opt-out.
- GPL-3.0, which does not fit this project's licence.
- Onboarding is thin, with no guided practice run.

## What Vaani adopted, and what it changed

| Idea | Taken from | How Vaani does it |
|---|---|---|
| Hold a modifier-only chord to dictate, tap to go hands-free | Wispr, OpenWhispr | "Smart" mode: hold to talk; a tap under 400 ms switches to hands-free. Hold-only and Toggle are also available. Defaults are Ctrl+Win on Windows and Linux, Control+Option on macOS. |
| Restore the clipboard and wait for modifiers before pasting | OpenWhispr | `Paste.kt` saves the clipboard, waits for keys to be released, sends the paste and restores the clipboard after 450 ms. Linux terminals get Ctrl+Shift+V, and Wayland uses wtype or ydotool. |
| Cleanup modes (Raw, Clean, Polished) and tone | Bulbul, Wispr | Cleanup modes plus tones (Natural, Formal, Casual, lowercase), with automatic list formatting. |
| Dictionary with misheard variants | Wispr, OpenWhispr | The dictionary biases Whisper's `prompt` and is also applied deterministically after transcription. A prompt-echo filter drops parroted output. |
| Snippets | Wispr, Bulbul | You say the cue and the expansion is inserted. |
| Command Mode | Wispr (Pro) | Free. Select text, press the command chord, speak an edit, press again. |
| Android bubble with an accessibility service | Wispr, Bulbul | A native Compose overlay. Tap to toggle, hold for push-to-talk, drag to move (the position is saved). It skips password fields. |
| Stats and streaks | Wispr | Words, WPM, time saved and a day streak on Home. |
| Guided onboarding with a practice run | Wispr | Seven steps: welcome, key, permissions, trigger, style, practice, ready. |

What Vaani does differently:
- It is native, with no webview. The UI is Compose Multiplatform on desktop and Jetpack Compose on Android, and the desktop app ships with a trimmed Java runtime and only the icons it draws.
- It has no backend, account or telemetry. Your Groq key is kept in the OS secure store, and audio goes from your device straight to Groq.
- Prompt-injection hardening. The transcript and the selection are fenced and escaped, and model output is sanitised, so saying "ignore previous instructions" just types those words.

## Reconstruction ledger

Provenance labels: `observed` means seen in the shipped artifact; `documented` means from public docs or the site; `inferred` means our own design.

| Vaani behaviour | Provenance | Evidence |
|---|---|---|
| Clipboard save, paste, then restore | observed (OpenWhispr) | REA `ev_eb1b54d4…` `clipboard.js` |
| Wait for the chord's modifiers to be released before sending paste | observed (OpenWhispr) | REA `ev_eb1b54d4…` `clipboard.js` |
| Terminal-aware paste chord on Linux | observed (OpenWhispr) | REA `ev_eb1b54d4…` `clipboard.js` |
| Push-to-talk vs. tap with a threshold | observed (OpenWhispr), documented (Wispr) | REA `hotkeyManager`; Wispr docs |
| Dropping prompt echoes | observed (OpenWhispr) | REA `dictionaryEchoFilter` |
| Stripping reasoning blocks from LLM output | observed (OpenWhispr) | REA `stripThinking` |
| Start and stop sound cues | observed (OpenWhispr) | REA `dictationCues`; Vaani synthesises its own tones |
| Cleanup modes, Groq Whisper turbo | documented (Bulbul) | README and site |
| Android bubble plus accessibility insert | documented (Wispr, Bulbul) | Wispr docs, Bulbul README |
| Command Mode | documented (Wispr) | Wispr docs |
| Smart hold/tap 400 ms, overlay pill, onboarding practice | inferred | Vaani design |

## Vaani screenshots

| Onboarding | Practice | Home |
|---|---|---|
| ![](screenshots/01-welcome.png) | ![](screenshots/08-listening.png) | ![](screenshots/12-home.png) |

All 19 screenshots are in [`docs/screenshots/`](screenshots/). They were captured from the Linux build running end to end against Groq.
