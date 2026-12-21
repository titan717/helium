# Security policy

## Reporting a vulnerability

Please do not open a public issue. Use GitHub's private vulnerability reporting instead: go to the Security tab, then "Report a vulnerability". We aim to reply within 7 days.

## Supported versions

Only the latest release gets security fixes.

## Design summary

- The Groq API key is kept in the OS secure store. If no keyring is available (for example on a headless Linux box without Secret Service), it falls back to a file readable only by you, `secret.key`, with mode 0600 inside a 0700 folder.
- Transcripts and selections are untrusted input to the language model. They are wrapped in escaped tags, and the system prompt treats them as content only. Output is sanitised, so reasoning blocks, code fences and leaked tags are stripped.
- All network traffic is HTTPS to `api.groq.com`. Android forbids cleartext traffic.
- The Android bubble service is not exported. The accessibility service can be bound only by the system, and it never writes into password fields.
- Release binaries are built on GitHub Actions with actions pinned to commit SHAs, and published with `SHA256SUMS.txt`.

The full review is in [docs/SECURITY-AUDIT.md](docs/SECURITY-AUDIT.md).
