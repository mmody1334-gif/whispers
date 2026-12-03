# whispers

Audiobook platform: search any book or novel in any language, listen with cover art and chapters.
Native Kotlin Android app + Cloudflare Pages Functions backend.

## Architecture

- **Backend** (`functions/`) — Cloudflare Pages Functions on `whispers.pages.dev`:
  - `GET /api/search?q=` — unified search: GoldenAudiobooks + LibriVox + Open Library (metadata/covers)
  - `GET /api/book?src=ga|lv&id=` — book details with playable chapter URLs
  - `GET /api/stream?u=` — whitelisted audio/cover proxy with Range support (seeking)
  - `GET /api/home` — curated home rows (server-driven, no app update needed to change content)
- **Android** (`android/`) — Kotlin + Jetpack Compose + Media3 (background playback, notification,
  speed control, sleep timer). Fully English or fully Arabic, chosen in Settings; book titles stay as-is.
- **CI** — GitHub Actions: APK build + release on every push to `main`; Cloudflare deploy on backend changes;
  emulator screenshot check (`emulator-check.yml`, manual).

## Secrets (repo settings)

- `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD` — stable release signing (fallback: debug key)
- `CLOUDFLARE_API_TOKEN` — Pages deploy token
- `vars.WHISPERS_API_BASE` — optional override of the API base URL
