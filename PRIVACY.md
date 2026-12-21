# Privacy

Vaani has no servers, accounts, analytics or telemetry.

| Data | Where it goes | Where it is stored |
|---|---|---|
| Your voice | Sent over HTTPS to Groq (`api.groq.com`) for transcription while you dictate | Not stored |
| Transcript, selected text (Command Mode) | Sent to Groq for cleanup or editing | In local history, if history is enabled |
| Groq API key | Sent only to Groq, in the `Authorization` header | OS secure store: macOS Keychain, Windows Credential Manager, Linux Secret Service, Android Keystore |
| Settings, dictionary, snippets | Nowhere | Local app folder |

Groq's handling of API data is covered by [Groq's privacy policy](https://groq.com/privacy-policy/).

- You can turn history off, or clear it, in Settings.
- Export creates a JSON file of your settings, dictionary, snippets and history. It never includes the API key.
- On Android, backups are disabled (`allowBackup=false`), so app data never leaves your phone through cloud backup.
- Local data folders:
  - Linux: `$XDG_DATA_HOME/vaani` (default `~/.local/share/vaani`)
  - macOS: `~/Library/Application Support/Vaani`
  - Windows: `%APPDATA%\Vaani`
