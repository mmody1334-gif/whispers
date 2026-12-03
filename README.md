# whispers

Audiobook platform: search any book or novel in any language, listen with cover art and verified chapter ordering.
Native Kotlin Android app + Cloudflare Pages Functions backend.

## Architecture

- **Backend** (`functions/`) — Cloudflare Pages Functions on `whispers.pages.dev`:
  - `GET /api/search?q=` — unified search: Rawy (`rw`, 2,500+ Arabic books) + IslamHouse (`ih`, 3,800+ Arabic audio) + Internet Archive (`ia`) + Podcasts via Fyyd & iTunes (`pod`) + GoldenAudiobooks (`ga`) + LibriVox (`lv`) + Open Library (cover enrichment)
  - `GET /api/book?src=rw|ih|ga|lv|ia|pod|lnk&id=` — book details with verified chapter ordering
  - `GET /api/author?name=&role=author|narrator` — author/narrator bibliography across providers
  - `GET /api/recommend?authors=&titles=&exclude=&lang=` — personalized & similar book recommendations
  - `GET /api/stream?u=` — whitelisted audio/cover proxy with Range support (seeking)
  - `GET /api/home` — curated home rows (Arabic-first, server-driven)
- **Android** (`android/`) — Kotlin + Jetpack Compose + Media3 (`MediaLibraryService` for Android Auto, home screen widget, 5-band Equalizer, Skip Silence, Loudness Boost, per-book speed, sleep timer fade-out & end-of-chapter, chapter completion checks, bookmarks, custom playlists, listening stats & daily goal, JSON backup).
- **CI** — GitHub Actions: APK build + release on every push to `main`; Cloudflare deploy on backend changes.

## Secrets (repo settings)

- `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD` — stable release signing in GitHub Secrets so new APKs install over the old app without losing data
- `CLOUDFLARE_API_TOKEN` — Pages deploy token
- `vars.WHISPERS_API_BASE` — optional override of the API base URL
