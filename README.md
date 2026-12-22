<p align="center"><img src="desktopApp/icons/helium.png" width="96" alt="Helium logo"></p>

<h1 align="center">Helium</h1>
<p align="center"><b>Lighter than typing.</b><br>Native voice typing for Android, Windows, macOS and Linux. No webview, no account, no telemetry.</p>

<p align="center">
  <a href="https://github.com/titan717/helium/releases/latest">Download</a> ·
  <a href="https://vaani-types.vercel.app">Website</a> ·
  <a href="docs/RESEARCH.md">Research</a> ·
  <a href="docs/SECURITY-AUDIT.md">Security audit</a>
</p>

<p align="center"><img src="docs/screenshots/12-home.png" width="760" alt="Helium home screen"></p>

Hold a shortcut in any app and talk. Helium transcribes with Groq's Whisper, removes the "ums", applies your corrections ("at 5, actually 6"), formats lists, and types the result where your cursor is. It usually finishes in under two seconds.

## Features

- Works in every app. On desktop it uses a global shortcut and pastes into the focused field. On Android it uses a floating bubble and an accessibility service.
- Three trigger modes:
  - Smart: hold to talk; a quick tap switches to hands-free.
  - Hold.
  - Toggle.
- Cleanup styles: Raw, Clean or Polished, combined with Natural, Formal, Casual or lowercase tone.
- Command Mode, Assistant and Translate modes, plus per-app styles for personal messages, work chat, email and other apps.
- Dictionary: names and jargon are spelled your way, and you can list how they usually get misheard.
- Snippets: say "my calendar link" and the full URL is inserted.
- History and stats: words, pace, time saved and a streak. Keep history, auto-delete it after 24 hours, or don't save it.
- Whisper's 99 languages, including mixed speech such as Hinglish.
- Bring your own Groq key. The key stays in your OS secure store, and audio goes from your device straight to Groq.

## Default shortcuts

| | Windows / Linux | macOS |
|---|---|---|
| Dictate | Ctrl + Win | Control + Option |
| Command Mode | Ctrl + Win + Alt | Control + Option + Command |
| Cancel | Esc | Esc |

You can change both shortcuts in Settings.

## Install

Grab the file for your system from the [latest release](https://github.com/titan717/helium/releases/latest):

| System | File |
|---|---|
| Windows 10/11 | `Helium-windows-x64.msi` or `Helium-windows-x64-setup.exe` |
| macOS (Apple silicon) | `Helium-macos-arm64.dmg` |
| macOS (Intel) | `Helium-macos-x64.dmg` |
| Debian / Ubuntu | `Helium-linux-amd64.deb` |
| Fedora / openSUSE | `Helium-linux-x86_64.rpm` |
| Other Linux | `Helium-linux-x86_64.tar.gz` (run `Helium/bin/Helium`) |
| Android 8+ | `Helium-android.apk` |

The desktop builds are not code-signed.
- macOS: the first time, right-click Helium.app and choose Open, or run `xattr -dr com.apple.quarantine /Applications/Helium.app`. Then allow Microphone and Accessibility when Helium asks.
- Windows: in SmartScreen, choose More info, then Run anyway.
- Any system: check your download against `SHA256SUMS.txt`.

You need a free Groq API key from [console.groq.com/keys](https://console.groq.com/keys). Onboarding walks you through adding it.

### Linux (Wayland)

The global shortcut works through XWayland on most desktops. To paste into native Wayland apps, install one of these:

- `wtype` (wlroots compositors such as Sway or Hyprland): `sudo apt install wtype`
- `ydotool` (GNOME and KDE): `sudo apt install ydotool`, then enable `ydotoold`

On X11, `xdotool` is optional. It lets Helium detect terminals so it can paste with Ctrl+Shift+V.

### Android

1. Install the APK. Allow installs from your browser if Android asks.
2. Open Helium and follow onboarding: microphone, "display over other apps", then the accessibility service. On Android 13 and later, if the accessibility toggle is greyed out, open App info, then the ⋮ menu, then "Allow restricted settings".
3. Tap the bubble to start or stop dictation. Long-press it for Assistant, Translate and Settings; drag it to the nearest screen edge.

Existing Android and desktop installs carry over your settings, dictionary and history. Android, Windows and macOS upgrades install in place. On Linux, remove the old Vaani package manually before installing Helium.

## Build from source

You need JDK 17. For Android you also need the Android SDK, with `ANDROID_HOME` set.

```bash
./gradlew :shared:desktopTest                                    # unit tests
VAANI_SKIP_ANDROID=1 ./gradlew :desktopApp:createDistributable   # desktop app for this OS
./gradlew :androidApp:assembleRelease                            # Android APK
```

## Architecture

```
shared/        Kotlin Multiplatform: Groq client, prompts, text rules, engine, Compose UI
desktopApp/    Compose Desktop: global hotkeys (JNativeHook), paste, tray, overlay pill, packaging
androidApp/    Jetpack Compose: floating bubble service, accessibility insert, Keystore secrets
```

The pipeline:
1. Record 16 kHz mono audio.
2. Encode it as WAV.
3. Transcribe with Groq `whisper-large-v3-turbo`, using your dictionary as the prompt.
4. Run deterministic fixes and snippets.
5. Clean up with an LLM (`openai/gpt-oss-120b`, with fallbacks).
6. Sanitise the output.
7. Insert it.

## Privacy and security

See [PRIVACY.md](PRIVACY.md), [SECURITY.md](SECURITY.md) and the [security audit](docs/SECURITY-AUDIT.md).

## License

Copyright (c) 2026 titan717. All rights reserved. The source is published for transparency and review. It is **not** open source: you may not copy, modify or redistribute it without written permission. See [LICENSE](LICENSE).
