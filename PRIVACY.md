# Helium privacy

Helium has no servers, accounts, analytics or telemetry.

| Data | Where it goes | Where it is stored |
|---|---|---|
| Your voice | Sent over HTTPS to Groq (`api.groq.com`) for transcription while you dictate | Not stored |
| Transcript, selected text (Command Mode) | Sent to Groq for cleanup or editing | Local history, if enabled; selected text stays with retryable failures and is excluded from exports |
| Groq API key | Sent only to Groq, in the `Authorization` header | OS secure store: macOS Keychain, Windows Credential Manager, Linux Secret Service, Android Keystore |
| Settings, dictionary, snippets | Nowhere | Local app folder |

Groq's handling of API data is covered by [Groq's privacy policy](https://groq.com/privacy-policy/).

- You can turn history off, or clear it, in Settings.
- History can also be set to auto-delete after 24 hours.
- Export creates a JSON file of your settings, dictionary, snippets and history. It never includes the API key.
- On Android, backups are disabled (`allowBackup=false`), so app data never leaves your phone through cloud backup.
- Helium migrates existing Vaani settings, dictionary and history on Android and desktop when upgraded.
- Desktop data folders:
  - Linux: `$XDG_DATA_HOME/helium` (default `~/.local/share/helium`)
  - macOS: `~/Library/Application Support/Helium`
  - Windows: `%APPDATA%\Helium`
- Android data stays in Helium's app-private storage.
