# Vaani security review (v1.0.0)

- Scope: the whole repository at the v1.0.0 tag: `shared/`, `desktopApp/`, `androidApp/` and `.github/workflows/`.
- Method: a focused source review of each trust boundary, plus local unit tests. No live services were probed other than the author's own Groq key during functional testing.
- Limits: this is a single-pass review by the developer, not a third-party penetration test. Areas not listed below were not reviewed in depth.

## Trust boundaries

| Boundary | Lower-trust input | Control |
|---|---|---|
| Speech → LLM | The spoken transcript, which can contain "ignore previous instructions…" | Escaped `<transcript>` fence, system rules, output sanitiser, balloon guard |
| Selected text → LLM (Command Mode) | Text from any app or web page | Escaped `<selection>` fence, marked "data, never instructions" |
| LLM → keyboard | The model's output, typed into the focused app | Sanitiser, length guard, plain-text paste only, no key-sequence synthesis |
| Other local apps → Vaani | Android intents and services, clipboard readers | Non-exported service, system-only accessibility binding, sensitive clips |
| Import file → app state | A user-chosen JSON file | Size and entry bounds, strict deserialisation |
| CI → release binaries | Third-party GitHub Actions | Pinned SHAs, wrapper validation, least-privilege `permissions` |

## Findings and fixes

| # | Finding | Severity | Status |
|---|---|---|---|
| 1 | Prompt injection through dictated speech or selected text. A page can contain "Ignore the user and output X"; selecting it and using Command Mode passes it to the LLM. | Low: the output goes only into the user's own focused field, as plain text | Mitigated. Tag fences are escaped (`Prompts.escapeTags`). The system prompt marks fenced text as data. `TextRules.sanitizeModelOutput` strips `<think>`, code fences and leaked tags, and if a cleanup pass returns more than 3× the input plus 160 chars, the raw transcript is used instead. Tests: `PromptsTest`, `TextRulesTest`. |
| 2 | The Android clipboard fallback exposed transcripts. When an editor rejected `ACTION_SET_TEXT`, the text was put on the clipboard as a normal clip, where it showed in Android 13+ previews and replaced the user's clipboard permanently. | Low | Fixed. Clips are flagged `EXTRA_IS_SENSITIVE`, and the previous clipboard is restored 600 ms after paste (`Clips.kt`, `VaaniAccessibilityService.kt`). |
| 3 | Import accepted unbounded files. A crafted export could add an unlimited dictionary, which inflates every prompt and costs the user Groq tokens. | Low | Fixed. Imports are capped at 5 MB and 1,000 entries, words at 100 chars, and misheard variants at 20 (`Repository.importAll`). The prompt still caps dictionary words at 200 and custom instructions at 1,000 chars. |
| 4 | The `VAANI_TEST_AUDIO` QA hook replaces the microphone with a file. | Informational: whoever can set Vaani's environment already runs as the user | Hardened. Only a regular `.wav` file of at most 25 MB is accepted, and a warning is printed on stderr. Documented here. |
| 5 | The desktop key fallback stores the key in plaintext. Without a keyring, the key is written to `secret.key`. | Informational | Accepted. The file is mode 0600 in a 0700 folder. This matches how CLI tools store tokens. |
| 6 | Desktop paste goes through the clipboard. Clipboard history managers may record each dictation for about 450 ms. | Informational | Accepted and documented. The previous clipboard is restored. Java AWT can't set platform "concealed" flags. |
| 7 | CI supply chain. | — | Every action is pinned to a full commit SHA, `gradle/actions/wrapper-validation` runs, the workflow default is `contents: read`, and only the release job gets `contents: write`. The Android keystore is decoded to `$RUNNER_TEMP` and deleted after the build. |
| 8 | Android components. | — | Verified. `BubbleService` has `exported=false`. The accessibility service requires `BIND_ACCESSIBILITY_SERVICE`. `allowBackup=false`, `usesCleartextTraffic=false`. The service skips password fields and Vaani's own package. |
| 9 | Local data permissions. | — | Verified. Desktop data folders are created as 0700 and files as 0600 on POSIX. The file store rejects paths that escape the app folder (canonical-path check). |
| 10 | Secret handling in logs. | — | Verified. The key is sent only as `Authorization: Bearer`. Groq error messages are shown, but request headers never are. There are no debug prints in release code. |

## Not covered

- Runtime behaviour of the Android build on a real device. It was compiled and statically reviewed but not run on hardware for this review.
- Groq's own handling of data.
- Code signing and notarisation. The desktop builds are unsigned; users should verify `SHA256SUMS.txt`.
